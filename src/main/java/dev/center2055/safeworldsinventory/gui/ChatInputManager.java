package dev.center2055.safeworldsinventory.gui;

import dev.center2055.safeworldsinventory.SafeWorldsInventoryPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Lightweight "type your answer in chat" helper for GUI flows that need a name
 * (create group, rename, custom world name). The player's next chat line is
 * captured, the message is suppressed, and the callback runs on the global
 * thread. Typing "cancel" aborts, and after a minute the prompt lapses so that later
 * chat is not swallowed.
 */
public final class ChatInputManager implements Listener {

    private static final long TIMEOUT_MILLIS = 60_000;

    private record Pending(Consumer<String> onInput, Runnable onCancel, long expires) {
    }

    private final SafeWorldsInventoryPlugin plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public ChatInputManager(SafeWorldsInventoryPlugin plugin) {
        this.plugin = plugin;
    }

    /** Ask the player to type a value. Closes their open menu first. */
    public void await(Player player, String legacyPrompt, Consumer<String> onInput, Runnable onCancel) {
        pending.put(player.getUniqueId(), new Pending(onInput, onCancel,
                System.currentTimeMillis() + TIMEOUT_MILLIS));
        plugin.platform().scheduler().runAtEntity(player, player::closeInventory, () -> {
        });
        player.sendMessage(dev.center2055.safeworldsinventory.util.Text.of(
                plugin.messages().prefix() + legacyPrompt
                        + " &7(within 60 seconds, or type &fcancel&7)"));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Pending p = pending.remove(player.getUniqueId());
        if (p == null || p.expires() < System.currentTimeMillis()) {
            return;
        }
        event.setCancelled(true); // do not broadcast the answer
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        // Run the callback off the async chat thread, on the global context.
        plugin.platform().scheduler().runGlobal(() -> {
            if (text.equalsIgnoreCase("cancel") || text.isEmpty()) {
                if (p.onCancel() != null) {
                    p.onCancel().run();
                }
            } else {
                p.onInput().accept(text);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    public void clear() {
        pending.clear();
    }
}
