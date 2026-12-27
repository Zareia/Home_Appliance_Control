/*
 * systick.h - 1 ms time base using the SysTick timer (polled, no interrupt).
 *
 * The board runs from the 16 MHz precision internal oscillator (PIOSC),
 * which is the reset default, so no PLL setup is needed.
 */
#ifndef SYSTICK_H
#define SYSTICK_H

#include <stdint.h>

#define SYSTEM_CLOCK_HZ  16000000UL

/* Start SysTick with a 1 ms period. */
void SysTick_Init(void);

/* Returns 1 once for every 1 ms period that has elapsed since the last call. */
uint8_t SysTick_TickElapsed(void);

#endif /* SYSTICK_H */
