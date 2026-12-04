#include "bluetooth.h"
#include "delay.h"

volatile uint8_t  bt_cmd = 0;
volatile uint8_t  bt_speed = 0;
volatile uint8_t  bt_ready = 0;
volatile uint32_t bt_last_tick = 0;

/* ------------------------------------------------------------------
 * 帧格式（5 字节）：
 *   0xAA | CMD | SPEED | CHK | 0x55
 *   CHK = 0xAA ^ CMD ^ SPEED
 *
 * 例：前进、速度 50
 *   AA 01 32 99 55      (0xAA ^ 0x01 ^ 0x32 = 0x99)
 * ------------------------------------------------------------------ */

#define FRAME_HEAD    0xAA
#define FRAME_TAIL    0x55
#define FRAME_GAP_MS  100      /* 帧内字节间隔超过此值就重新同步 */
#define SPEED_MAX     100

void Bluetooth_Init(void) {
    GPIO_InitTypeDef  GPIO_InitStructure;
    USART_InitTypeDef USART_InitStructure;
    NVIC_InitTypeDef  NVIC_InitStructure;

    RCC_APB2PeriphClockCmd(RCC_APB2Periph_GPIOA | RCC_APB2Periph_USART1, ENABLE);

    /* PA9  TX  复用推挽 */
    GPIO_InitStructure.GPIO_Mode  = GPIO_Mode_AF_PP;
    GPIO_InitStructure.GPIO_Speed = GPIO_Speed_50MHz;
    GPIO_InitStructure.GPIO_Pin   = GPIO_Pin_9;
    GPIO_Init(GPIOA, &GPIO_InitStructure);

    /* PA10 RX  浮空输入 */
    GPIO_InitStructure.GPIO_Mode = GPIO_Mode_IN_FLOATING;
    GPIO_InitStructure.GPIO_Pin  = GPIO_Pin_10;
    GPIO_Init(GPIOA, &GPIO_InitStructure);

    USART_InitStructure.USART_BaudRate            = 9600;
    USART_InitStructure.USART_WordLength          = USART_WordLength_8b;
    USART_InitStructure.USART_StopBits            = USART_StopBits_1;
    USART_InitStructure.USART_Parity              = USART_Parity_No;
    USART_InitStructure.USART_Mode                = USART_Mode_Rx | USART_Mode_Tx;
    USART_InitStructure.USART_HardwareFlowControl = USART_HardwareFlowControl_None;
    USART_Init(USART1, &USART_InitStructure);

    USART_ITConfig(USART1, USART_IT_RXNE, ENABLE);
    USART_Cmd(USART1, ENABLE);

    NVIC_InitStructure.NVIC_IRQChannel                   = USART1_IRQn;
    NVIC_InitStructure.NVIC_IRQChannelPreemptionPriority = 1;
    NVIC_InitStructure.NVIC_IRQChannelSubPriority        = 0;
    NVIC_InitStructure.NVIC_IRQChannelCmd                = ENABLE;
    NVIC_Init(&NVIC_InitStructure);
}

/*
 * 逐字节收帧，在 USART1_IRQHandler 里调用。
 *
 * 修复说明：
 *   原实现只有 state 0~3，把第 4 个字节同时当成「校验和」和「帧尾」，
 *   导致只有 CMD ^ SPEED == 0xFF 的怪帧才能通过，正常帧全被丢弃。
 *   这里改成 5 个状态：CMD / SPEED / CHK / TAIL 各占一个状态。
 */
void Bluetooth_RxByte(uint8_t byte) {
    static uint8_t  state = 0;
    static uint8_t  buf[3];          /* CMD, SPEED, CHK */
    static uint32_t last_tick = 0;

    uint32_t now = Delay_GetMs();

    /* 半截帧超时复位：被干扰后不会永远卡在中间状态 */
    if (state != 0 && (uint32_t)(now - last_tick) > FRAME_GAP_MS) {
        state = 0;
    }
    last_tick = now;

    switch (state) {
    case 0:
        if (byte == FRAME_HEAD) {
            state = 1;
        }
        break;

    case 1:
        buf[0] = byte;               /* CMD */
        state = 2;
        break;

    case 2:
        buf[1] = byte;               /* SPEED */
        state = 3;
        break;

    case 3:
        buf[2] = byte;               /* CHK */
        state = 4;
        break;

    case 4:                          /* TAIL */
        if (byte == FRAME_TAIL &&
            buf[2] == (uint8_t)(FRAME_HEAD ^ buf[0] ^ buf[1])) {

            uint8_t sp = buf[1];
            if (sp > SPEED_MAX) {
                sp = SPEED_MAX;      /* 限幅，防止 PWM 溢出 */
            }

            bt_cmd       = buf[0];
            bt_speed     = sp;
            bt_last_tick = now;
            bt_ready     = 1;
        }
        state = 0;
        break;

    default:
        state = 0;
        break;
    }
}
