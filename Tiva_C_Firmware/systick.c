/*
 * systick.c - 1 ms time base using the SysTick timer (polled, no interrupt).
 */
#include "systick.h"
#include "tm4c123gh6pm.h"

#define SYSTICK_RELOAD_1MS  ((SYSTEM_CLOCK_HZ / 1000UL) - 1UL)

void SysTick_Init(void)
{
    NVIC_ST_CTRL_R    = 0;                     /* disable while configuring    */
    NVIC_ST_RELOAD_R  = SYSTICK_RELOAD_1MS;    /* 16 000 cycles = 1 ms         */
    NVIC_ST_CURRENT_R = 0;                     /* any write clears the counter */
    NVIC_ST_CTRL_R    = NVIC_ST_CTRL_CLK_SRC   /* core clock                   */
                      | NVIC_ST_CTRL_ENABLE;   /* run, no interrupt            */
}

uint8_t SysTick_TickElapsed(void)
{
    /* COUNT flag is set when the counter wraps and is cleared by this read. */
    return (NVIC_ST_CTRL_R & NVIC_ST_CTRL_COUNT) ? 1U : 0U;
}
