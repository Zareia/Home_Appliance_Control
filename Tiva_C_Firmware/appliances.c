/*
 * appliances.c - Relays (lamp PA2, plug PA3) and magnetic door switch (PA4).
 */
#include "appliances.h"
#include "tm4c123gh6pm.h"

#define PA2   0x04U
#define PA3   0x08U
#define PA4   0x10U

/* Bit-specific data register addresses: only the masked pin is affected. */
#define LAMP_PIN  (*((volatile uint32_t *)(GPIO_PORTA_DATA_BITS_R + PA2)))
#define PLUG_PIN  (*((volatile uint32_t *)(GPIO_PORTA_DATA_BITS_R + PA3)))
#define DOOR_PIN  (*((volatile uint32_t *)(GPIO_PORTA_DATA_BITS_R + PA4)))

static uint8_t   lampOn = 0;
static uint8_t   plugOn = 0;
static DoorState doorState;
static uint16_t  doorStableMs = 0;

static void Relay_Write(volatile uint32_t *pinReg, uint32_t pinMask, uint8_t on)
{
#if RELAY_ACTIVE_LOW
    *pinReg = on ? 0U : pinMask;
#else
    *pinReg = on ? pinMask : 0U;
#endif
}

static DoorState Door_ReadRaw(void)
{
    uint8_t pinLow = (DOOR_PIN == 0U) ? 1U : 0U;
#if DOOR_CLOSED_WHEN_LOW
    return pinLow ? DOOR_CLOSED : DOOR_OPEN;
#else
    return pinLow ? DOOR_OPEN : DOOR_CLOSED;
#endif
}

void Appliances_Init(void)
{
    volatile uint32_t settle;

    SYSCTL_RCGCGPIO_R |= SYSCTL_RCGCGPIO_R0;
    while ((SYSCTL_PRGPIO_R & SYSCTL_PRGPIO_R0) == 0) { }

    /* Plain digital GPIO on PA2..PA4 (PA0/PA1 are left for the debug UART). */
    GPIO_PORTA_AFSEL_R &= ~(PA2 | PA3 | PA4);
    GPIO_PORTA_PCTL_R  &= ~(GPIO_PCTL_PA2_M | GPIO_PCTL_PA3_M | GPIO_PCTL_PA4_M);
    GPIO_PORTA_AMSEL_R &= ~(PA2 | PA3 | PA4);
    GPIO_PORTA_DEN_R   |=  (PA2 | PA3 | PA4);

    /* Relays: write the OFF level before turning the pins into outputs,
     * so the relays do not click on during start-up.                    */
#if RELAY_OPEN_DRAIN
    GPIO_PORTA_ODR_R   |=  (PA2 | PA3);
#else
    GPIO_PORTA_ODR_R   &= ~(PA2 | PA3);
#endif
    Relay_Write(&LAMP_PIN, PA2, 0);
    Relay_Write(&PLUG_PIN, PA3, 0);
    GPIO_PORTA_DIR_R   |=  (PA2 | PA3);

    /* Door switch: input with internal pull-up (switch pulls it to GND). */
    GPIO_PORTA_DIR_R   &= ~PA4;
    GPIO_PORTA_PUR_R   |=  PA4;

    for (settle = 0; settle < 1000U; settle++) { }   /* let the pull-up settle */
    doorState    = Door_ReadRaw();
    doorStableMs = 0;
}

void Lamp_Set(uint8_t on)
{
    lampOn = on ? 1U : 0U;
    Relay_Write(&LAMP_PIN, PA2, lampOn);
}

uint8_t Lamp_Get(void)
{
    return lampOn;
}

void Plug_Set(uint8_t on)
{
    plugOn = on ? 1U : 0U;
    Relay_Write(&PLUG_PIN, PA3, plugOn);
}

uint8_t Plug_Get(void)
{
    return plugOn;
}

uint8_t Door_Update1ms(void)
{
    if (Door_ReadRaw() == doorState) {
        doorStableMs = 0;                 /* no change pending */
        return 0;
    }

    /* The input differs from the accepted state: count how long it stays so. */
    if (++doorStableMs < DOOR_DEBOUNCE_MS) {
        return 0;
    }

    doorState    = (doorState == DOOR_OPEN) ? DOOR_CLOSED : DOOR_OPEN;
    doorStableMs = 0;
    return 1;
}

DoorState Door_Get(void)
{
    return doorState;
}
