#include "stm32f10x.h"
#include "delay.h"
#include "motor.h"
#include "bluetooth.h"
#include "control.h"

int main(void) {
    Delay_Init();
    Motor_GPIO_Init();
    Motor_PWM_Init();
    Bluetooth_Init();

    while (1) {
        Control_Task();
    }
}
