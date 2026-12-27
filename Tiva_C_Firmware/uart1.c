/*
 * uart1.c - UART1 driver for the HC-05 Bluetooth module (PB0 = U1Rx, PB1 = U1Tx).
 */
#include "uart1.h"
#include "systick.h"
#include "tm4c123gh6pm.h"

#define UART1_BAUD       9600UL

/* Baud divisor = SysClk / (16 * baud) = 16 000 000 / 153 600 = 104.1667
 *   integer part    = 104
 *   fractional part = round(0.1667 * 64) = 11                              */
#define UART1_IBRD       104U
#define UART1_FBRD       11U

#define PB0_PB1          0x03U
#define TX_BUFFER_SIZE   256U          /* must be a power of two */

static char              txBuffer[TX_BUFFER_SIZE];
static uint16_t txHead = 0;   /* next free slot   (main loop only, no ISR) */
static uint16_t txTail = 0;   /* next byte to send (main loop only, no ISR) */

void UART1_Init(void)
{
    /* 1. Clock UART1 and GPIO port B, then wait until both are ready. */
    SYSCTL_RCGCUART_R |= SYSCTL_RCGCUART_R1;
    SYSCTL_RCGCGPIO_R |= SYSCTL_RCGCGPIO_R1;
    while ((SYSCTL_PRUART_R & SYSCTL_PRUART_R1) == 0) { }
    while ((SYSCTL_PRGPIO_R & SYSCTL_PRGPIO_R1) == 0) { }

    /* 2. PB0/PB1 as UART1 alternate function, digital. */
    GPIO_PORTB_AFSEL_R |= PB0_PB1;
    GPIO_PORTB_PCTL_R   = (GPIO_PORTB_PCTL_R & ~(GPIO_PCTL_PB0_M | GPIO_PCTL_PB1_M))
                        | GPIO_PCTL_PB0_U1RX | GPIO_PCTL_PB1_U1TX;
    GPIO_PORTB_AMSEL_R &= ~PB0_PB1;
    GPIO_PORTB_DEN_R   |= PB0_PB1;

    /* 3. UART1: 9600 baud, 8N1, FIFOs on, system clock as source. */
    UART1_CTL_R  &= ~UART_CTL_UARTEN;
    UART1_IBRD_R  = UART1_IBRD;
    UART1_FBRD_R  = UART1_FBRD;
    UART1_LCRH_R  = UART_LCRH_WLEN_8 | UART_LCRH_FEN;
    UART1_CC_R    = UART_CC_CS_SYSCLK;
    UART1_CTL_R   = UART_CTL_UARTEN | UART_CTL_TXE | UART_CTL_RXE;
}

uint8_t UART1_ReadChar(char *c)
{
    uint32_t data;

    if (UART1_FR_R & UART_FR_RXFE) {
        return 0;                               /* receive FIFO empty */
    }

    data = UART1_DR_R;
    if (data & (UART_DR_OE | UART_DR_BE | UART_DR_PE | UART_DR_FE)) {
        UART1_ECR_R = 0;                        /* clear error flags, drop byte */
        return 0;
    }

    *c = (char)(data & 0xFFU);
    return 1;
}

void UART1_WriteChar(char c)
{
    uint16_t next = (uint16_t)((txHead + 1U) & (TX_BUFFER_SIZE - 1U));

    if (next == txTail) {
        return;                                 /* buffer full: drop */
    }
    txBuffer[txHead] = c;
    txHead = next;
}

void UART1_WriteString(const char *s)
{
    while (*s != '\0') {
        UART1_WriteChar(*s++);
    }
}

void UART1_Service(void)
{
    while ((txTail != txHead) && ((UART1_FR_R & UART_FR_TXFF) == 0)) {
        UART1_DR_R = (uint32_t)(uint8_t)txBuffer[txTail];
        txTail = (uint16_t)((txTail + 1U) & (TX_BUFFER_SIZE - 1U));
    }
}
