/*
 * lm35.c - LM35 temperature sensor on PE3 (AIN0) using ADC0, sample sequencer 3.
 */
#include "lm35.h"
#include "tm4c123gh6pm.h"

#define PE3             0x08U
#define SS3             0x08U          /* sample sequencer 3 bit */
#define ADC_FULL_SCALE  4096UL
#define VREF_MV         3300UL         /* VDDA = 3.3 V            */

void LM35_Init(void)
{
    /* 1. Clock ADC0 and GPIO port E, then wait until both are ready. */
    SYSCTL_RCGCADC_R  |= SYSCTL_RCGCADC_R0;
    SYSCTL_RCGCGPIO_R |= SYSCTL_RCGCGPIO_R4;
    while ((SYSCTL_PRADC_R  & SYSCTL_PRADC_R0)  == 0) { }
    while ((SYSCTL_PRGPIO_R & SYSCTL_PRGPIO_R4) == 0) { }

    /* 2. PE3 as analog input AIN0. */
    GPIO_PORTE_DIR_R   &= ~PE3;
    GPIO_PORTE_AFSEL_R |=  PE3;
    GPIO_PORTE_DEN_R   &= ~PE3;
    GPIO_PORTE_AMSEL_R |=  PE3;

    /* 3. ADC0 SS3: software trigger, one sample from AIN0, flag when done. */
    ADC0_ACTSS_R &= ~SS3;                               /* disable SS3 while configuring */
    ADC0_EMUX_R  &= ~ADC_EMUX_EM3_M;                    /* trigger = processor (PSSI)    */
    ADC0_SSMUX3_R = 0;                                  /* channel AIN0 (PE3)            */
    ADC0_SSCTL3_R = ADC_SSCTL3_IE0 | ADC_SSCTL3_END0;   /* set RIS, single sample        */
    ADC0_SAC_R    = ADC_SAC_AVG_64X;                    /* hardware averaging            */
    ADC0_IM_R    &= ~SS3;                               /* polled, no interrupt          */
    ADC0_ACTSS_R |=  SS3;                               /* enable SS3                    */
}

uint16_t LM35_ReadRaw(void)
{
    uint16_t result;

    ADC0_PSSI_R = SS3;                       /* start conversion   */
    while ((ADC0_RIS_R & SS3) == 0) { }      /* wait (~64 us)      */
    result = (uint16_t)(ADC0_SSFIFO3_R & 0xFFFU);
    ADC0_ISC_R = SS3;                        /* clear the flag     */
    return result;
}

int32_t LM35_RawToTenths(uint32_t rawSum, uint32_t count)
{
    /* tenths = (rawSum / count) * 3300 / 4096, rounded to nearest. */
    uint32_t denominator = ADC_FULL_SCALE * count;

    if (count == 0U) {
        return 0;
    }
    return (int32_t)((rawSum * VREF_MV + denominator / 2U) / denominator);
}
