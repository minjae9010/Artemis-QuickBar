// SPDX-License-Identifier: GPL-3.0-only
#ifndef ARTEMIS_QUICKBAR_APOLLO_CONTROL_STREAM_H
#define ARTEMIS_QUICKBAR_APOLLO_CONTROL_STREAM_H

#include <stdint.h>

void AqSendApolloServerCommand(uint8_t commandId);

void AqSendKeepAlive(void);

#endif
