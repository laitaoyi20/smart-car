#include "control.h"
#include "motor.h"
#include "bluetooth.h"
#include "delay.h"

/* 命令字（与手机 App 约定） */
#define CMD_STOP        0x00
#define CMD_FORWARD     0x01
#define CMD_BACKWARD    0x02
#define CMD_LEFT        0x03    /* 差速左转 */
#define CMD_RIGHT       0x04    /* 差速右转 */
#define CMD_SPIN_LEFT   0x05    /* 原地左旋 */
#define CMD_SPIN_RIGHT  0x06    /* 原地右旋 */

#define LINK_TIMEOUT_MS 500     /* 超过这个时间没收到有效帧就刹车 */
#define SPEED_MIN       0
#define SPEED_MAX       100

/* 原地旋转的固定速度：不跟随 高/中/低 档位，避免原地打转过快 */
#define SPIN_SPEED      50

/* 差速转弯的内侧轮比例：内侧 = speed / TURN_INNER_DIV
 * 数值越大 → 内外轮速度差越大 → 转弯越急
 * 原来是 speed / 2（差一半），现在改成 / 4，内侧只剩 25% */
#define TURN_INNER_DIV  4

/*
 * 主控制任务，在主循环里反复调用。
 *
 * 本版改动：
 *   1. 原地旋转固定 50，不受档位影响
 *   2. 差速转弯角度加大（内侧轮 speed/4）
 *   3. 停止 / 断连一律用「短接制动」而不是「滑行」，刹车才有劲
 */
void Control_Task(void) {
    /* 1. 断连保护：500 ms 没有有效帧 → 立即制动 */
    if ((uint32_t)(Delay_GetMs() - bt_last_tick) > LINK_TIMEOUT_MS) {
        Motor_Brake();
        return;
    }

    /* 2. 没有新指令就直接返回，不重复刷电机 */
    if (!bt_ready) {
        return;
    }

    /* 3. 取走指令（先读数据，再清标志） */
    uint8_t cmd   = bt_cmd;
    int16_t speed = (int16_t)bt_speed;
    bt_ready = 0;

    if (speed < SPEED_MIN) {
        speed = SPEED_MIN;
    }
    if (speed > SPEED_MAX) {
        speed = SPEED_MAX;
    }

    /* 4. 映射到电机 */
    switch (cmd) {
    case CMD_FORWARD:
        Motor_Set(speed, speed);
        break;

    case CMD_BACKWARD:
        Motor_Set(-speed, -speed);
        break;

    case CMD_LEFT:
        Motor_Set(speed / TURN_INNER_DIV, speed);
        break;

    case CMD_RIGHT:
        Motor_Set(speed, speed / TURN_INNER_DIV);
        break;

    case CMD_SPIN_LEFT:
        Motor_Set(-SPIN_SPEED, SPIN_SPEED);
        break;

    case CMD_SPIN_RIGHT:
        Motor_Set(SPIN_SPEED, -SPIN_SPEED);
        break;

    case CMD_STOP:
    default:
        Motor_Brake();          /* 短接制动，不是滑行 */
        break;
    }
}
