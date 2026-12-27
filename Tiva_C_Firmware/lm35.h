/*
 * lm35.h - LM35 temperature sensor on PE3 (AIN0) using ADC0, sample sequencer 3.
 *
 * LM35 output: 10 mV per degree C.  ADC: 12 bits, 0 .. 3.3 V.
 *   temperature [0.1 C] = raw * 3300 mV / 4096 / (1 mV per 0.1 C)
 */
#ifndef LM35_H
#define LM35_H

#include <stdint.h>

void LM35_Init(void);

/* One conversion (the ADC averages 64 samples in hardware). Returns 0..4095. */
uint16_t LM35_ReadRaw(void);

/* Convert the sum of 'count' raw readings to tenths of a degree C (rounded). */
int32_t LM35_RawToTenths(uint32_t rawSum, uint32_t count);

#endif /* LM35_H */
