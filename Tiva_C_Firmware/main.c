/*
 * Home Appliances Control - TM4C123GH6PM firmware
 * CSE322 / CSE411s: Introduction to Embedded Systems, Fall 2026
 *
 * Pin map
 *   PA2  lamp relay IN            PE3  LM35 OUT (AIN0)
 *   PA3  plug relay IN            PB0  HC-05 TXD (U1Rx)
 *   PA4  magnetic door switch     PB1  HC-05 RXD (U1Tx)
 *
 * Program structure: one non-blocking super-loop driven by a 1 ms SysTick.
 *   every pass   : execute received Bluetooth commands, send queued bytes
 *   every 1 ms   : debounce the door switch, send DOOR:x on a change
 *   every 100 ms : take one LM35 reading (64x hardware averaged)
 *   every 1 s    : average the 10 readings, send TEMP:x, update ALARM
 */
#include <stdint.h>
#include "tm4c123gh6pm.h"
#include "systick.h"
#include "uart1.h"
#include "lm35.h"
#include "appliances.h"
#include "protocol.h"
#include "app.h"

#define TEMP_SAMPLE_PERIOD_MS   100U
#define TEMP_REPORT_PERIOD_MS   1000U

static int32_t temperatureTenths = 0;
static int32_t limitC            = DEFAULT_LIMIT_C;
static uint8_t alarmOn           = 0;

/* ------------------------------------------------------------------------ */

/* Alarm is on while temperature > limit; send ALARM:x only when it changes. */
static void UpdateAlarm(void)
{
    uint8_t newAlarm = (temperatureTenths > (limitC * 10)) ? 1U : 0U;

    if (newAlarm != alarmOn) {
        alarmOn = newAlarm;
        Protocol_SendAlarm(alarmOn);
    }
}

int32_t App_GetTemperatureTenths(void)
{
    return temperatureTenths;
}

uint8_t App_GetAlarm(void)
{
    return alarmOn;
}

void App_SetLimit(int32_t newLimitC)
{
    limitC = newLimitC;
    UpdateAlarm();
}

/* ------------------------------------------------------------------------ */

int main(void)
{
    uint32_t rawSum    = 0;
    uint32_t rawCount  = 0;
    uint16_t sampleMs  = 0;
    uint16_t reportMs  = 0;

    Appliances_Init();          /* relays OFF first */
    LM35_Init();
    UART1_Init();
    SysTick_Init();

    /* First reading so a STATUS? sent right after power-up has a value. */
    temperatureTenths = LM35_RawToTenths(LM35_ReadRaw(), 1U);

    while (1)
    {
        Protocol_PollRx();

        if (SysTick_TickElapsed())
        {
            if (Door_Update1ms()) {
                Protocol_SendDoor(Door_Get());
            }

            if (++sampleMs >= TEMP_SAMPLE_PERIOD_MS) {
                sampleMs = 0;
                rawSum  += LM35_ReadRaw();
                rawCount++;
            }

            if (++reportMs >= TEMP_REPORT_PERIOD_MS) {
                reportMs = 0;
                temperatureTenths = LM35_RawToTenths(rawSum, rawCount);
                rawSum   = 0;
                rawCount = 0;
                Protocol_SendTemperature(temperatureTenths);
                UpdateAlarm();
            }
        }

        UART1_Service();
    }
}
