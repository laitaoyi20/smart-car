#ifndef __MOTOR_H
#define __MOTOR_H

#include "stm32f10x.h"

void Motor_GPIO_Init(void);
void Motor_PWM_Init(void);
void Motor_Set(int16_t left, int16_t right);
void Motor_Brake(void);
void Motor_Stop(void);

#endif
