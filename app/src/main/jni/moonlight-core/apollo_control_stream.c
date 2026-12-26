// SPDX-License-Identifier: GPL-3.0-only
// Apollo command framing adapted from Yukino Song's Artemis core change 84af637.
// Compile the pinned Moonlight control stream in this translation unit so the
// extension can use its existing encrypted send path without forking the core.
#include "moonlight-common-c/src/ControlStream.c"
#include "apollo_control_stream.h"

void AqSendApolloServerCommand(uint8_t commandId) {
    // The Java menu only exposes commands advertised by Apollo. Never send an
    // Apollo command over an inactive or legacy unencrypted control stream.
    if (!IS_SUNSHINE() || !encryptedControlStream || peer == NULL) {
        return;
    }

    const uint8_t payload[4] = {commandId, 0, 0, 0};
    const short packetType = 0x3000;
    const uint8_t serverControlChannel = 0x08;
    sendMessageAndForget(packetType, sizeof(payload), payload, serverControlChannel,
                         ENET_PACKET_FLAG_RELIABLE, false);
}

// Match the optional keepalive in the Artemis c9994368 control stream.
void AqSendKeepAlive(void) {
    if (!IS_SUNSHINE() || !encryptedControlStream || peer == NULL || stopping) {
        return;
    }
    const uint8_t payload[] = {0xaa, 0x55, 0xaa, 0x55};
    sendMessageAndForget(0, sizeof(payload), payload, 0x08, ENET_PACKET_FLAG_RELIABLE, false);
}
