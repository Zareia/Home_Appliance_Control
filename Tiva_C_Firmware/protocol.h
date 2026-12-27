/*
 * protocol.h - ASCII line protocol between the app and the board.
 *
 * Every message is one line of ASCII text ending in '\n' (9600 baud).
 *
 *   App -> board                 Board -> app
 *   LAMP:1 / LAMP:0              TEMP:27.5            every second
 *   PLUG:1 / PLUG:0              DOOR:OPEN / CLOSED   on every door change
 *   LIMIT:<whole number>         ALARM:1 / ALARM:0    when the alarm changes
 *   STATUS?                      ACK:<command>        after LAMP, PLUG, LIMIT
 *                                STATUS:LAMP=1,PLUG=0,DOOR=CLOSED,TEMP=27.5,ALARM=0
 *
 * See Bluetooth_Protocol.pdf for the full specification.
 */
#ifndef PROTOCOL_H
#define PROTOCOL_H

#include <stdint.h>
#include "appliances.h"

/* Read received bytes, assemble lines and execute complete commands. */
void Protocol_PollRx(void);

void Protocol_SendTemperature(int32_t tenths);
void Protocol_SendDoor(DoorState state);
void Protocol_SendAlarm(uint8_t on);

#endif /* PROTOCOL_H */
