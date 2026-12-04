#include "delay.h"

static volatile uint32_t g_ms = 0;

void Delay_Init(void) {
    SysTick_Config(SystemCoreClock / 1000);   // 1 ms 中断一次
}

void Delay_TickInc(void) {
    g_ms++;
}

void Delay_ms(uint32_t ms) {
    uint32_t start = g_ms;
    while ((g_ms - start) < ms);
}

uint32_t Delay_GetMs(void) {
    return g_ms;
}
