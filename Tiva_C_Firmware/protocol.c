/*
 * protocol.c - ASCII line protocol between the app and the board.
 */
#include <string.h>
#include "protocol.h"
#include "uart1.h"
#include "app.h"

#define LINE_MAX_LEN   32U     /* longest accepted command, without '\n' */
#define LIMIT_MAX_DIGITS 6U

static char    rxLine[LINE_MAX_LEN + 1U];
static uint8_t rxLen      = 0;
static uint8_t rxOverflow = 0;

/* ------------------------------------------------------------------------ */
/* Number formatting (no printf, keeps the image small)                      */
/* ------------------------------------------------------------------------ */

/* Writes the decimal text of 'value' into buf, returns the number of chars. */
static uint8_t FormatInt(char *buf, int32_t value)
{
    char     digits[11];
    uint8_t  n = 0;
    uint8_t  len = 0;
    uint32_t mag = (value < 0) ? (uint32_t)(-value) : (uint32_t)value;

    if (value < 0) {
        buf[len++] = '-';
    }
    do {
        digits[n++] = (char)('0' + (mag % 10U));
        mag /= 10U;
    } while (mag != 0U);
    while (n > 0U) {
        buf[len++] = digits[--n];
    }
    buf[len] = '\0';
    return len;
}

/* Writes tenths of a degree as "<int>.<digit>", e.g. 275 -> "27.5". */
static void FormatTenths(char *buf, int32_t tenths)
{
    uint32_t mag = (tenths < 0) ? (uint32_t)(-tenths) : (uint32_t)tenths;
    uint8_t  len = 0;

    if (tenths < 0) {
        buf[len++] = '-';
    }
    len += FormatInt(&buf[len], (int32_t)(mag / 10U));
    buf[len++] = '.';
    buf[len++] = (char)('0' + (mag % 10U));
    buf[len]   = '\0';
}

/* ------------------------------------------------------------------------ */
/* Outgoing messages                                                         */
/* ------------------------------------------------------------------------ */

static void SendLine(const char *text)
{
    UART1_WriteString(text);
    UART1_WriteChar('\n');
}

static void SendAck(const char *command)
{
    UART1_WriteString("ACK:");
    SendLine(command);
}

void Protocol_SendTemperature(int32_t tenths)
{
    char value[16];

    FormatTenths(value, tenths);
    UART1_WriteString("TEMP:");
    SendLine(value);
}

void Protocol_SendDoor(DoorState state)
{
    SendLine((state == DOOR_OPEN) ? "DOOR:OPEN" : "DOOR:CLOSED");
}

void Protocol_SendAlarm(uint8_t on)
{
    SendLine(on ? "ALARM:1" : "ALARM:0");
}

static void SendStatus(void)
{
    char value[16];

    UART1_WriteString(Lamp_Get() ? "STATUS:LAMP=1" : "STATUS:LAMP=0");
    UART1_WriteString(Plug_Get() ? ",PLUG=1" : ",PLUG=0");
    UART1_WriteString((Door_Get() == DOOR_OPEN) ? ",DOOR=OPEN" : ",DOOR=CLOSED");
    FormatTenths(value, App_GetTemperatureTenths());
    UART1_WriteString(",TEMP=");
    UART1_WriteString(value);
    SendLine(App_GetAlarm() ? ",ALARM=1" : ",ALARM=0");
}

/* ------------------------------------------------------------------------ */
/* Incoming commands                                                         */
/* ------------------------------------------------------------------------ */

/* Parses an optional '-' followed by 1..6 digits. Returns 1 on success. */
static uint8_t ParseWholeNumber(const char *text, int32_t *out)
{
    int32_t value    = 0;
    uint8_t negative = 0;
    uint8_t digits   = 0;

    if (*text == '-') {
        negative = 1;
        text++;
    }
    while (*text != '\0') {
        if ((*text < '0') || (*text > '9') || (digits >= LIMIT_MAX_DIGITS)) {
            return 0;
        }
        value = (value * 10) + (int32_t)(*text - '0');
        digits++;
        text++;
    }
    if (digits == 0U) {
        return 0;
    }
    *out = negative ? -value : value;
    return 1;
}

static void HandleLine(const char *line)
{
    int32_t limit;

    if (strcmp(line, "LAMP:1") == 0) {
        Lamp_Set(1);
        SendAck(line);
    } else if (strcmp(line, "LAMP:0") == 0) {
        Lamp_Set(0);
        SendAck(line);
    } else if (strcmp(line, "PLUG:1") == 0) {
        Plug_Set(1);
        SendAck(line);
    } else if (strcmp(line, "PLUG:0") == 0) {
        Plug_Set(0);
        SendAck(line);
    } else if ((strncmp(line, "LIMIT:", 6) == 0) && ParseWholeNumber(&line[6], &limit)) {
        SendAck(line);
        App_SetLimit(limit);           /* may send ALARM:x right after the ACK */
    } else if (strcmp(line, "STATUS?") == 0) {
        SendStatus();
    }
    /* Anything else is not a valid command and is ignored. */
}

void Protocol_PollRx(void)
{
    char c;

    while (UART1_ReadChar(&c)) {
        if ((c == '\n') || (c == '\r')) {
            /* End of line ('\r' is accepted so "\r\n" terminals also work). */
            if ((rxLen > 0U) && !rxOverflow) {
                rxLine[rxLen] = '\0';
                HandleLine(rxLine);
            }
            rxLen      = 0;
            rxOverflow = 0;
        } else if (rxLen < LINE_MAX_LEN) {
            rxLine[rxLen++] = c;
        } else {
            rxOverflow = 1;            /* too long: discard the whole line */
        }
    }
}
