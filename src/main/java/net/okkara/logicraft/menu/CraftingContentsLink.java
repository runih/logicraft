package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.network.ExtensionLinksPacket;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.pipe.CraftingContents;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.network.CraftingContentsPacket;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Everything a menu needs for the Contents tab, shared by the Crafting pipe and the Crafting
 * module. {@link #showing} is mirrored on both sides through the menu buttons; while the server's
 * copy is on, {@link #tick} keeps the client's list fresh.
 */
public final class CraftingContentsLink {

    public static final int BUTTON_SHOW = 90;
    public static final int BUTTON_HIDE = 91;
    public static final int BUTTON_SEND_ALL = 92;
    public static final int BUTTON_EXTENSIONS = 93;
    /** Toggles the n-th extension candidate: {@code BUTTON_TOGGLE_BASE + n}. */
    public static final int BUTTON_TOGGLE_BASE = 94;
    public static final int MAX_EXTENSIONS = 6;

    /** One Extension pipe next to the crafter's machine, as listed on the Extensions tab. */
    public record ExtensionEntry(BlockPos pos, boolean linked, List<ItemStack> items) {
    }

    private static final int REFRESH_INTERVAL_TICKS = 10;

    private final Supplier<PipeBlockEntity> pipe;
    private boolean showing;
    private boolean extensions;
    private int cooldown;
    private List<ExtensionEntry> extensionEntries = List.of();
    private List<CraftingContents.Entry> contents = List.of();

    /** {@code pipe} resolves the pipe the crafter hangs off, or null when there is none (yet). */
    public CraftingContentsLink(Supplier<PipeBlockEntity> pipe) {
        this.pipe = pipe;
    }

    /** True while either tab hides the recipe setup. */
    public boolean showing() {
        return showing || extensions;
    }

    public boolean contentsTab() {
        return showing;
    }

    public boolean extensionsTab() {
        return extensions;
    }

    /** Client side: the tab was switched; the matching button goes to the server separately. */
    public void setTab(boolean contents, boolean extensions) {
        this.showing = contents;
        this.extensions = extensions;
    }

    public List<ExtensionEntry> extensionEntries() {
        return extensionEntries;
    }

    public void setExtensionEntries(List<ExtensionEntry> entries) {
        this.extensionEntries = entries;
    }

    public List<CraftingContents.Entry> contents() {
        return contents;
    }

    public void setContents(List<CraftingContents.Entry> contents) {
        this.contents = contents;
    }

    /** Server side. */
    public boolean handleButton(Player player, int id) {
        boolean toggle = id >= BUTTON_TOGGLE_BASE && id < BUTTON_TOGGLE_BASE + MAX_EXTENSIONS;
        if (id != BUTTON_SHOW && id != BUTTON_HIDE && id != BUTTON_SEND_ALL && id != BUTTON_EXTENSIONS && !toggle) {
            return false;
        }
        if (id == BUTTON_HIDE) {
            showing = false;
            extensions = false;
            return true;
        }
        PipeBlockEntity target = pipe.get();
        if (id == BUTTON_EXTENSIONS || toggle) {
            showing = false;
            extensions = true;
            if (toggle && target instanceof ModularPipeBlockEntity modular) {
                List<BlockPos> candidates = modular.extensionCandidates();
                int index = id - BUTTON_TOGGLE_BASE;
                if (index < candidates.size()) {
                    modular.toggleExtensionLink(candidates.get(index));
                }
            }
            cooldown = 0;
            tick(player);
            return true;
        }
        showing = true;
        extensions = false;
        if (id == BUTTON_SEND_ALL && target != null) {
            int moved = CraftingContents.sendAllToNetwork(target);
            player.displayClientMessage(Component.translatable(moved > 0
                    ? "gui.logicraft.crafting_contents.sent" : "gui.logicraft.crafting_contents.nothing_sent", moved), true);
        }
        cooldown = 0;
        tick(player);
        return true;
    }

    /** Server side, every tick the menu is open. */
    public void tick(Player player) {
        if (!showing() || !(player instanceof ServerPlayer serverPlayer) || --cooldown > 0) {
            return;
        }
        cooldown = REFRESH_INTERVAL_TICKS;
        @Nullable PipeBlockEntity target = pipe.get();
        if (extensions) {
            List<ExtensionEntry> entries = new ArrayList<>();
            if (target instanceof ModularPipeBlockEntity modular && modular.getLevel() != null) {
                for (BlockPos pos : modular.extensionCandidates()) {
                    if (entries.size() < MAX_EXTENSIONS && modular.getLevel().getBlockEntity(pos) instanceof ModularPipeBlockEntity ext) {
                        entries.add(new ExtensionEntry(pos, modular.isExtensionLinked(pos), ext.extensionItems()));
                    }
                }
            }
            PacketDistributor.sendToPlayer(serverPlayer, new ExtensionLinksPacket(entries));
            return;
        }
        PacketDistributor.sendToPlayer(serverPlayer, new CraftingContentsPacket(target == null ? List.of() : CraftingContents.snapshot(target)));
    }
}
