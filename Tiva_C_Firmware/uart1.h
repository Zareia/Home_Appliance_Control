/*
 * uart1.h - UART1 driver for the HC-05 Bluetooth module.
 *
 *   PB0 = U1Rx  (connect to HC-05 TXD)
 *   PB1 = U1Tx  (connect to HC-05 RXD)
 *   9600 baud, 8 data bits, no parity, 1 stop bit.
 *
 * Transmission is non-blocking: text is copied into a software ring buffer
 * and UART1_Service() moves it into the hardware FIFO from the main loop,
 * so the program never stalls while a reply is being sent.
 */
#ifndef UART1_H
#define UART1_H

#include <stdint.h>

void UART1_Init(void);

/* Returns 1 and stores the byte in *c if a byte was received without error. */
uint8_t UART1_ReadChar(char *c);

/* Queue text for transmission (dropped if the buffer is full). */
void UART1_WriteChar(char c);
void UART1_WriteString(const char *s);

/* Move queued bytes into the UART transmit FIFO. Call every loop pass. */
void UART1_Service(void);

#endif /* UART1_H */
