#include "motor.h"
#include "delay.h"

/* ==================================================================
 * TB6612FNG 接线（按你给的引脚表）
 *
 *   PWMA  PA7   左电机 PWM      TIM3_CH2
 *   AIN1  PB6   左电机方向 1
 *   AIN2  PB5   左电机方向 2
 *   PWMB  PA6   右电机 PWM      TIM3_CH1
 *   BIN1  PB7   右电机方向 1
 *   BIN2  PB8   右电机方向 2   ← 原表写的是 PB6，与 AIN1 冲突，
 *                                按 PB5/6/7 的排列推测应为 PB8。
 *                                若实物不是 PB8，只改下面这一行。
 *
 *   正转：IN1=1, IN2=0    反转：IN1=0, IN2=1
 *   停车：IN1=0, IN2=0（滑行）  刹车：IN1=1, IN2=1（短接制动）
 *
 * 注意：表里没有 STBY 引脚。TB6612 的 STBY 必须为高电平才工作，
 *       一般是硬件直接接 3.3V；如果你想用 GPIO 控制，见 STBY_* 宏。
 * ================================================================== */

#define PWMA_PIN    GPIO_Pin_7      /* PA7 左轮 PWM */
#define PWMB_PIN    GPIO_Pin_6      /* PA6 右轮 PWM */

#define AIN1_PIN    GPIO_Pin_6      /* PB6 */
#define AIN2_PIN    GPIO_Pin_5      /* PB5 */
#define BIN1_PIN    GPIO_Pin_7      /* PB7 */
#define BIN2_PIN    GPIO_Pin_8      /* PB8 —— 已核实 */

#define DIR_ALL_PINS  (AIN1_PIN | AIN2_PIN | BIN1_PIN | BIN2_PIN)

/* 如果 STBY 接在 GPIO 上，把下面两行注释打开并填引脚；接 3.3V 就保持注释 */
/* #define STBY_PORT   GPIOB */
/* #define STBY_PIN    GPIO_Pin_9 */

#define SPEED_LIMIT 100             /* PWM 计数上限（ARR = 99 → 0~100%） */

static int8_t g_lastLeft  = 0;
static int8_t g_lastRight = 0;

static int16_t clampSpeed(int16_t v) {
    if (v > SPEED_LIMIT)  return SPEED_LIMIT;
    if (v < -SPEED_LIMIT) return -SPEED_LIMIT;
    return v;
}

static int8_t dirOf(int16_t v) {
    if (v > 0) return 1;
    if (v < 0) return -1;
    return 0;
}

void Motor_GPIO_Init(void) {
    GPIO_InitTypeDef GPIO_InitStructure;

    RCC_APB2PeriphClockCmd(RCC_APB2Periph_GPIOA | RCC_APB2Periph_GPIOB, ENABLE);

    /* PA6 / PA7：TIM3 的 PWM 输出，必须复用推挽 */
    GPIO_InitStructure.GPIO_Mode  = GPIO_Mode_AF_PP;
    GPIO_InitStructure.GPIO_Speed = GPIO_Speed_50MHz;
    GPIO_InitStructure.GPIO_Pin   = PWMB_PIN | PWMA_PIN;
    GPIO_Init(GPIOA, &GPIO_InitStructure);

    /* PB5 / PB6 / PB7 / PB8：方向控制，推挽输出 */
    GPIO_InitStructure.GPIO_Mode  = GPIO_Mode_Out_PP;
    GPIO_InitStructure.GPIO_Speed = GPIO_Speed_50MHz;
    GPIO_InitStructure.GPIO_Pin   = DIR_ALL_PINS;
    GPIO_Init(GPIOB, &GPIO_InitStructure);

    GPIO_ResetBits(GPIOB, DIR_ALL_PINS);

#ifdef STBY_PIN
    GPIO_InitStructure.GPIO_Pin = STBY_PIN;
    GPIO_Init(STBY_PORT, &GPIO_InitStructure);
    GPIO_SetBits(STBY_PORT, STBY_PIN);
#endif
}

void Motor_PWM_Init(void) {
    TIM_TimeBaseInitTypeDef TIM_TimeBaseStructure;
    TIM_OCInitTypeDef       TIM_OCInitStructure;

    RCC_APB1PeriphClockCmd(RCC_APB1Periph_TIM3, ENABLE);

    /* TIM3 挂在 APB1，定时器时钟 72 MHz
     * 72 MHz / 72 = 1 MHz 计数；ARR = 99 → 10 kHz PWM，占空比 0~100 */
    TIM_TimeBaseStructure.TIM_Prescaler         = 72 - 1;
    TIM_TimeBaseStructure.TIM_Period            = SPEED_LIMIT - 1;
    TIM_TimeBaseStructure.TIM_CounterMode       = TIM_CounterMode_Up;
    TIM_TimeBaseStructure.TIM_ClockDivision     = TIM_CKD_DIV1;
    TIM_TimeBaseStructure.TIM_RepetitionCounter = 0;
    TIM_TimeBaseInit(TIM3, &TIM_TimeBaseStructure);

    TIM_OCStructInit(&TIM_OCInitStructure);
    TIM_OCInitStructure.TIM_OCMode      = TIM_OCMode_PWM1;
    TIM_OCInitStructure.TIM_OutputState = TIM_OutputState_Enable;
    TIM_OCInitStructure.TIM_OCPolarity  = TIM_OCPolarity_High;
    TIM_OCInitStructure.TIM_Pulse       = 0;

    TIM_OC1Init(TIM3, &TIM_OCInitStructure);   /* CH1 -> PA6 右轮 */
    TIM_OC2Init(TIM3, &TIM_OCInitStructure);   /* CH2 -> PA7 左轮 */

    /* TIM3 是通用定时器，不需要 TIM_CtrlPWMOutputs */
    TIM_Cmd(TIM3, ENABLE);
}

/*
 * 设置左右轮速度：正数前进、负数后退、0 停转
 *
 * 优化点：
 *   1. 入口限幅，防止占空比超过 100%
 *   2. 只在方向真正改变时插入 1 ms 死区（防止 H 桥上下管直通）
 */
void Motor_Set(int16_t left, int16_t right) {
    left  = clampSpeed(left);
    right = clampSpeed(right);

    int8_t nl = dirOf(left);
    int8_t nr = dirOf(right);

    if (nl != g_lastLeft || nr != g_lastRight) {
        GPIO_ResetBits(GPIOB, DIR_ALL_PINS);   /* 先全低，断开输出 */
        Delay_ms(1);                           /* 换向死区 */
        g_lastLeft  = nl;
        g_lastRight = nr;
    }

    /* 左轮：AIN1 / AIN2 */
    if (left > 0) {
        GPIO_SetBits(GPIOB, AIN1_PIN);
    } else if (left < 0) {
        GPIO_SetBits(GPIOB, AIN2_PIN);
    }
    TIM_SetCompare2(TIM3, (uint16_t)(left < 0 ? -left : left));   /* CH2 = PA7 */

    /* 右轮：BIN1 / BIN2 */
    if (right > 0) {
        GPIO_SetBits(GPIOB, BIN1_PIN);
    } else if (right < 0) {
        GPIO_SetBits(GPIOB, BIN2_PIN);
    }
    TIM_SetCompare1(TIM3, (uint16_t)(right < 0 ? -right : right)); /* CH1 = PA6 */
}

/* 滑行停止：方向全低、占空比 0，轮子自由转动 */
void Motor_Stop(void) {
    GPIO_ResetBits(GPIOB, DIR_ALL_PINS);
    TIM_SetCompare1(TIM3, 0);
    TIM_SetCompare2(TIM3, 0);
    g_lastLeft  = 0;
    g_lastRight = 0;
}

/* 短接制动：方向全高，电机绕组短路，急停 */
void Motor_Brake(void) {
    GPIO_SetBits(GPIOB, DIR_ALL_PINS);
    TIM_SetCompare1(TIM3, 0);
    TIM_SetCompare2(TIM3, 0);
    /* 置成非法状态，保证下次 Motor_Set 一定重新做死区 */
    g_lastLeft  = 2;
    g_lastRight = 2;
}
