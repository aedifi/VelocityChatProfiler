package aedifi.chatprofiler.listener;

import aedifi.chatprofiler.platform.Platform;
import aedifi.chatprofiler.rewrite.ProtocolMappingRegistry;
import aedifi.chatprofiler.rewrite.SignedChatContent;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper;
import com.github.retrooper.packetevents.protocol.chat.ChatType;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19_1;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19_3;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisguisedChat;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import net.kyori.adventure.text.Component;
import org.slf4j.Logger;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ChatRewriteListener implements PacketListener {

    private final Platform platform;
    private final ProtocolMappingRegistry registry;
    private final Logger logger;
    private final Set<ClientVersion> warnedVersions = ConcurrentHashMap.newKeySet();
    private final Set<ClientVersion> droppedVersions = ConcurrentHashMap.newKeySet();

    public ChatRewriteListener(Platform platform, ProtocolMappingRegistry registry, Logger logger) {
        this.platform = platform;
        this.registry = registry;
        this.logger = logger;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!platform.getConfig().isBlockChatReports()) {
            return;
        }
        if (event.getPacketType() != PacketType.Play.Server.CHAT_MESSAGE) {
            return;
        }

        ClientVersion clientVersion = event.getUser().getClientVersion();
        if (clientVersion.isOlderThan(ClientVersion.V_1_19_1)) {
            return;
        }

        // Fail closed, so signed packet is never forwarded
        event.setCancelled(true);
        int readerIndex = ByteBufHelper.readerIndex(event.getByteBuf());
        try {
            rewrite(event, clientVersion);
        } catch (Throwable throwable) {
            if (platform.getConfig().isLogCompatibilityWarnings() && warnedVersions.add(clientVersion)) {
                logger.warn("Chat profiler failed to rewrite CHAT_MESSAGE for client {} using route {}. Falling back to plaintext system messages.",
                        clientVersion, registry.describeRoute(clientVersion), throwable);
            }
            sendPlainFallback(event, clientVersion, readerIndex);
        }
    }

    private void rewrite(PacketSendEvent event, ClientVersion clientVersion) {
        WrapperPlayServerChatMessage wrapper = new WrapperPlayServerChatMessage(event);
        ChatMessage message = wrapper.getMessage();
        Component content = message.getChatContent();
        ChatType.Bound chatFormatting = null;

        if (message instanceof ChatMessage_v1_19_3 modernMessage) {
            content = modernMessage.getUnsignedChatContent().orElse(content);
            chatFormatting = modernMessage.getChatFormatting();
        } else if (message instanceof ChatMessage_v1_19_1 signedMessage) {
            if (signedMessage.getUnsignedChatContent() != null) {
                content = signedMessage.getUnsignedChatContent();
            }
            chatFormatting = signedMessage.getChatFormatting();
        }

        switch (registry.resolve(clientVersion)) {
            case DISGUISED_CHAT -> {
                if (chatFormatting == null) {
                    event.getUser().sendPacketSilently(new WrapperPlayServerSystemChatMessage(false, content));
                } else {
                    event.getUser().sendPacketSilently(new WrapperPlayServerDisguisedChat(content, chatFormatting));
                }
            }
            case SYSTEM_CHAT -> event.getUser().sendPacketSilently(new WrapperPlayServerSystemChatMessage(false, content));
        }
    }

    private void sendPlainFallback(PacketSendEvent event, ClientVersion clientVersion, int readerIndex) {
        try {
            ByteBufHelper.readerIndex(event.getByteBuf(), readerIndex);
            SignedChatContent signed = SignedChatContent.read(
                    PacketWrapper.createUniversalPacketWrapper(event.getByteBuf(), event.getServerVersion()), clientVersion);
            String text = platform.getPlayerName(signed.sender())
                    .map(name -> "<" + name + "> " + signed.content())
                    .orElse(signed.content());
            platform.sendSystemMessage(event.getUser().getUUID(), Component.text(text));
        } catch (Throwable throwable) {
            if (droppedVersions.add(clientVersion)) {
                logger.warn("Chat profiler could not read plain CHAT_MESSAGE for client {}. Message dropped.",
                        clientVersion, throwable);
            }
        }
    }
}
