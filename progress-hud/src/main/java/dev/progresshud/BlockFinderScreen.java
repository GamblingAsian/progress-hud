package dev.progresshud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Blocks on the left, filtered by the search box. On the right the mines that have the chosen one, most of it first. */
public class BlockFinderScreen extends Screen {
    private static final BlockFinder FINDER = BlockFinder.load();

    private static final int PAD = 6;
    private static final int BLOCK_ROW = 18;
    private static final int MINE_ROW = 24;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GOLD = 0xFFFFAA00;
    private static final int GREEN = 0xFF55FF55;

    private final Map<String, ItemStack> icons = new HashMap<>();
    private String query;
    private List<BlockFinder.Block> blocks = List.of();
    private BlockFinder.Block chosen;
    private List<BlockFinder.Result> mines = List.of();
    private int firstBlock;
    private int firstMine;

    // The panel, set in init.
    private int left;
    private int right;
    private int middle;
    private int top;
    private int bottom;

    public BlockFinderScreen(String query) {
        super(Component.translatable("screen.progresshud.finder"));
        this.query = query;
        this.search(query);
    }

    static BlockFinder finder() {
        return FINDER;
    }

    @Override
    protected void init() {
        int panel = Math.min(this.width - 12, 420);
        this.left = (this.width - panel) / 2;
        this.right = this.left + panel;
        this.middle = this.left + 140;
        this.top = Math.max(6, (this.height - 300) / 2);
        this.bottom = this.height - this.top;
        EditBox box = new EditBox(this.font, this.left + PAD, this.top + PAD, this.middle - this.left - PAD * 2, 18, this.title);
        box.setHint(Component.translatable("screen.progresshud.finder.hint"));
        box.setMaxLength(40);
        box.setValue(this.query);
        // Set after the value, so that a resize keeps the chosen block.
        box.setResponder(this::search);
        this.addRenderableWidget(box);
        this.setInitialFocus(box);
        this.firstBlock = Math.clamp(this.firstBlock, 0, this.hiddenBlocks());
        this.firstMine = Math.clamp(this.firstMine, 0, this.hiddenMines());
    }

    private void search(String typed) {
        this.query = typed;
        this.blocks = FINDER.search(typed);
        this.firstBlock = 0;
        this.choose(typed.isBlank() || this.blocks.isEmpty() ? null : this.blocks.getFirst());
    }

    private void choose(BlockFinder.Block block) {
        this.chosen = block;
        this.mines = block == null ? List.of() : FINDER.minesWith(block);
        this.firstMine = 0;
    }

    private int blocksTop() {
        return this.top + PAD + 18 + 4;
    }

    private int minesTop() {
        return this.top + PAD + 26;
    }

    private int listBottom() {
        return this.bottom - PAD - 12;
    }

    private int visibleBlocks() {
        return Math.max(1, (this.listBottom() - this.blocksTop()) / BLOCK_ROW);
    }

    private int visibleMines() {
        return Math.max(1, (this.listBottom() - this.minesTop()) / MINE_ROW);
    }

    private int hiddenBlocks() {
        return Math.max(0, this.blocks.size() - this.visibleBlocks());
    }

    private int hiddenMines() {
        return Math.max(0, this.mines.size() - this.visibleMines());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(this.left, this.top, this.right, this.bottom, 0xE0101010);
        graphics.fill(this.middle, this.top + PAD, this.middle + 1, this.listBottom(), 0x40FFFFFF);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        this.drawBlocks(graphics);
        this.drawMines(graphics);
        this.text(graphics, Component.translatable("screen.progresshud.finder.note").getString(),
                this.left + PAD, this.bottom - PAD - 8, this.right - this.left - PAD * 2, GRAY);
    }

    private void drawBlocks(GuiGraphicsExtractor graphics) {
        int shown = Math.min(this.visibleBlocks(), this.blocks.size());
        for (int row = 0; row < shown; row++) {
            BlockFinder.Block block = this.blocks.get(this.firstBlock + row);
            int y = this.blocksTop() + row * BLOCK_ROW;
            if (block.equals(this.chosen)) {
                graphics.fill(this.left + PAD, y, this.middle - PAD, y + BLOCK_ROW, 0x50FFFFFF);
            }
            ItemStack icon = this.icon(block);
            if (!icon.isEmpty()) {
                graphics.item(icon, this.left + PAD + 1, y + 1);
            }
            this.text(graphics, block.name(), this.left + PAD + 20, y + 5, this.middle - this.left - PAD * 2 - 22, WHITE);
        }
        if (this.blocks.isEmpty()) {
            this.text(graphics, Component.translatable("screen.progresshud.finder.none").getString(),
                    this.left + PAD, this.blocksTop() + 5, this.middle - this.left - PAD * 2, GRAY);
        }
        scrollBar(graphics, this.middle - 4, this.blocksTop(), this.visibleBlocks() * BLOCK_ROW, this.firstBlock, this.visibleBlocks(), this.blocks.size());
    }

    private void drawMines(GuiGraphicsExtractor graphics) {
        int x = this.middle + PAD + 2;
        int end = this.right - PAD - 4;
        if (this.chosen == null) {
            this.text(graphics, Component.translatable("screen.progresshud.finder.pick").getString(), x, this.top + PAD + 5, end - x, GRAY);
            return;
        }
        this.text(graphics, this.chosen.name(), x, this.top + PAD, end - x, GOLD);
        String price = this.chosen.price().isEmpty() ? "" : " · " + this.chosen.price() + " gems each";
        this.text(graphics, this.mines.size() + (this.mines.size() == 1 ? " mine" : " mines") + price, x, this.top + PAD + 11, end - x, GRAY);
        int shown = Math.min(this.visibleMines(), this.mines.size());
        for (int row = 0; row < shown; row++) {
            BlockFinder.Result mine = this.mines.get(this.firstMine + row);
            int y = this.minesTop() + row * MINE_ROW;
            graphics.fill(x, y, end, y + 1, 0x30FFFFFF);
            int percent = this.font.width(mine.percent());
            graphics.text(this.font, mine.percent(), end - percent, y + 3, mine.place() == 1 ? GREEN : WHITE, true);
            this.text(graphics, mine.place() + ". " + mine.mine(), x, y + 3, end - x - percent - 4, mine.place() == 1 ? GREEN : WHITE);
            this.text(graphics, mine.rarity() + " · " + mine.access(), x, y + 13, end - x, GRAY);
        }
        scrollBar(graphics, this.right - PAD, this.minesTop(), this.visibleMines() * MINE_ROW, this.firstMine, this.visibleMines(), this.mines.size());
    }

    /** Draws text, shortened if it is wider than the room for it. */
    private void text(GuiGraphicsExtractor graphics, String text, int x, int y, int room, int color) {
        if (this.font.width(text) > room) {
            text = this.font.plainSubstrByWidth(text, room - this.font.width("...")) + "...";
        }
        graphics.text(this.font, text, x, y, color, true);
    }

    private static void scrollBar(GuiGraphicsExtractor graphics, int x, int y, int height, int first, int visible, int total) {
        if (total <= visible) {
            return;
        }
        int thumb = Math.max(8, height * visible / total);
        int offset = (height - thumb) * first / (total - visible);
        graphics.fill(x, y, x + 2, y + height, 0x30FFFFFF);
        graphics.fill(x, y + offset, x + 2, y + offset + thumb, 0xFFAAAAAA);
    }

    /** Empty for the server's own blocks. */
    private ItemStack icon(BlockFinder.Block block) {
        return this.icons.computeIfAbsent(block.item(), id -> {
            Identifier parsed = id.isEmpty() ? null : Identifier.tryParse(id);
            Item item = parsed == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(parsed).orElse(Items.AIR);
            return new ItemStack(item);
        });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int row = (int) Math.floor((event.y() - this.blocksTop()) / BLOCK_ROW);
        if (event.x() >= this.left + PAD && event.x() < this.middle - PAD && row >= 0 && row < this.visibleBlocks()
                && this.firstBlock + row < this.blocks.size()) {
            this.choose(this.blocks.get(this.firstBlock + row));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) Math.signum(scrollY);
        if (mouseX < this.middle) {
            this.firstBlock = Math.clamp(this.firstBlock - step, 0, this.hiddenBlocks());
        } else {
            this.firstMine = Math.clamp(this.firstMine - step, 0, this.hiddenMines());
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** For the in-game test. */
    BlockFinder.Block chosen() {
        return this.chosen;
    }
}
