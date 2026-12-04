#ifndef __DELAY_H
#define __DELAY_H

#include "stm32f10x.h"

void Delay_Init(void);
void Delay_TickInc(void);      // ← 这一行必须有
void Delay_ms(uint32_t ms);
uint32_t Delay_GetMs(void);

#endif
