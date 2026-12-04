#ifndef __BLUETOOTH_H
#define __BLUETOOTH_H

#include "stm32f10x.h"

extern volatile uint8_t  bt_cmd;
extern volatile uint8_t  bt_speed;
extern volatile uint8_t  bt_ready;
extern volatile uint32_t bt_last_tick;

void Bluetooth_Init(void);
void Bluetooth_RxByte(uint8_t byte);

#endif
