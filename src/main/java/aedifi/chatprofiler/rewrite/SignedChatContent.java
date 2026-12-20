package aedifi.chatprofiler.rewrite;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;

import java.util.UUID;

public record SignedChatContent(UUID sender, String content) {

    private static final int SIGNATURE_LENGTH = 256;
    private static final int MAX_CONTENT_LENGTH = 256;

    public static SignedChatContent read(PacketWrapper<?> wrapper, ClientVersion version) {
        UUID sender;
        if (version.isNewerThanOrEquals(ClientVersion.V_1_19_3)) {
            if (version.isNewerThanOrEquals(ClientVersion.V_1_21_5)) {
                wrapper.readVarInt(); // global index
            }
            sender = wrapper.readUUID();
            wrapper.readVarInt(); // index
            wrapper.readOptional(reader -> reader.readBytes(SIGNATURE_LENGTH));
        } else {
            wrapper.readOptional(PacketWrapper::readByteArray); // previous signature
            sender = wrapper.readUUID();
            wrapper.readByteArray(); // header signature
        }
        return new SignedChatContent(sender, wrapper.readString(MAX_CONTENT_LENGTH));
    }
}
