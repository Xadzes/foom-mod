package com.foom.client;

import static com.foom.client.CrystalPalette.GOLD;
import static com.foom.client.CrystalPalette.INK;
import static com.foom.client.CrystalPalette.PANEL;
import static com.foom.client.CrystalPalette.PURPLE;
import static com.foom.client.CrystalPalette.RED;
import static com.foom.client.CrystalPalette.SIDEBAR;
import static com.foom.client.CrystalPalette.TEXT;
import static com.foom.client.CrystalPalette.TURQUOISE;

import com.foom.Foom;
import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.GuideGear;
import com.foom.contract.GuideNetwork;
import com.foom.contract.GuideNetwork.Action;
import com.foom.contract.GuideNetwork.View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FittingMultiLineTextWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GuideScreen extends Screen {
    private enum Page {
        HOME, FOOMS, DELIVERY, WORLD, HELP, UPGRADES, UPGRADES_2, MATERIALS, MINE, ANATOMY,
        ASCENDED_ETHER, TURRETS, TURRET_COMPONENTS, RACKS, RACKS_2, RACKS_3, TRADING, CARAVANS, CRYSTAL_BUILDING, MINERALS,
        BREEDING, BREEDING_PAIR, BREEDING_INHERITANCE, BREEDING_GROWTH
    }

    private final Deque<Page> previous = new ArrayDeque<>();
    private Page page = Page.HOME;
    private View state;
    private UUID displayedContract;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int contentX;
    private int innerWidth;
    private List<RecipeDisplay> displayedRecipes = List.of();
    private List<ItemStack> starterItems = List.of();
    private ItemStack hoveredRecipeItem = ItemStack.EMPTY;

    private GuideScreen(View state) {
        super(label("title"));
        this.state = state;
    }

    public static void receive(View view) {
        var client = Minecraft.getInstance();
        ContractClient.guideTarget(view.tracked(), view.showHud());
        if (view.open()) {
            client.setScreen(new GuideScreen(view));
        } else if (client.screen instanceof GuideScreen guide) {
            guide.state = view;
            guide.rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        panelWidth = Math.min(424, width - 16);
        panelHeight = Math.min(232, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        int sidebar = Math.max(92, panelWidth / 4);
        contentX = left + sidebar + 17;
        innerWidth = panelWidth - sidebar - 30;
        displayedRecipes = switch (page) {
            case UPGRADES -> recipes("upgrades", "tree_eater", "water_walkers", "feather_glider");
            case UPGRADES_2 -> recipes("upgrades_2", "lava_walkers", "icarus_wings", "crystal_core");
            case MATERIALS -> recipes("materials", "small_magic_crystal", "saturated_magic_crystal", "concentrated_magic_crystal");
            case ASCENDED_ETHER -> recipes("ascended_ether", "ascended_ether_core");
            case RACKS -> recipes("racks", "diamond_strap", "light_rack", "medium_rack");
            case RACKS_2 -> recipes("racks_2", "twin_light_rack", "mixed_rack", "twin_medium_rack");
            case RACKS_3 -> recipes("racks_3", "heavy_rack", "defensive_rack");
            case TURRETS -> recipes("turrets", "crystal_turret", "fire_turret", "water_turret", "earth_cannon", "earth_core");
            case TURRET_COMPONENTS -> recipes("turret_components", "crystal_turret_from_components",
                    "fire_turret_from_components", "water_turret_from_components");
            case TRADING -> recipes("trading", "crystal_trade_terminal");
            case BREEDING -> recipes("breeding", "life_bud");
            default -> List.of();
        };
        starterItems = page == Page.HOME ? GuideGear.starterItems() : List.of();
        Page[] tabs = {Page.HOME, Page.FOOMS, Page.DELIVERY, Page.WORLD, Page.HELP,
                Page.UPGRADES, Page.UPGRADES_2, Page.MATERIALS};
        for (int index = 0; index < tabs.length; index++) {
            Page tab = tabs[index];
            button(label(pageKey(tab)), left + 9, top + 41 + index * 20, sidebar - 7, () -> go(tab)).active = page != tab;
        }
        int footer = top + panelHeight - 25;
        button(label("back"), left + 9, footer, sidebar - 7, () -> {
            page = previous.pop();
            rebuildWidgets();
        }).active = !previous.isEmpty();
        button(label("home"), left + panelWidth - 77, footer, 66, () -> {
            previous.clear();
            page = Page.HOME;
            rebuildWidgets();
        }).active = page != Page.HOME;
        if (page == Page.HOME) homeButtons();
        if (page == Page.MINE) deliveryButtons();
        if (page == Page.FOOMS) {
            int linkWidth = (innerWidth - 82) / 2;
            button(label("anatomy"), contentX, footer, linkWidth, () -> go(Page.ANATOMY));
            button(label("breeding_link"), contentX + linkWidth + 4, footer, linkWidth, () -> go(Page.BREEDING));
        }
        Page breedingNext = switch (page) {
            case ANATOMY -> Page.BREEDING;
            case BREEDING -> Page.BREEDING_PAIR;
            case BREEDING_PAIR -> Page.BREEDING_INHERITANCE;
            case BREEDING_INHERITANCE -> Page.BREEDING_GROWTH;
            default -> null;
        };
        if (breedingNext != null) {
            button(label(page == Page.ANATOMY ? "breeding_link" : pageKey(breedingNext)), contentX, footer,
                    Math.min(innerWidth - 78, 160), () -> go(breedingNext));
        }
        if (hasBreedingText()) {
            String key = pageKey(page);
            Component text = label(key + ".1").copy().append("\n\n")
                    .append(label(key + ".2")).append("\n\n").append(label(key + ".3"));
            addTextPanel(text, top + 55, footer);
        }
        if (page == Page.TRADING) {
            Component text = label("trading.coins").copy().append("\n\n").append(label("trading.master"));
            addTextPanel(text, top + 117, footer);
        }
        if (page == Page.MATERIALS) {
            button(label("crystal_building"), contentX, footer, Math.min(innerWidth - 78, 160),
                    () -> go(Page.CRYSTAL_BUILDING));
        }
        if (page == Page.CRYSTAL_BUILDING) {
            button(label("minerals"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.MINERALS));
            addTextPanel(label("crystal_building.crafting").copy().append("\n\n")
                    .append(label("crystal_building.cutting")), top + 55, footer);
        }
        if (page == Page.MINERALS) addTextPanel(label("minerals.body"), top + 55, footer);
        if (page == Page.WORLD || page == Page.UPGRADES_2) {
            button(label("ascended_ether"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.ASCENDED_ETHER));
        }
        if (page == Page.WORLD) {
            button(label("caravans"), contentX, footer - 22, Math.min(innerWidth - 78, 160), () -> go(Page.CARAVANS));
        }
        if (page == Page.UPGRADES) {
            button(label("turrets"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.TURRETS));
        }
        if (page == Page.TURRETS) {
            button(label("turret_components"), contentX, footer, Math.min(innerWidth - 78, 160),
                    () -> go(Page.TURRET_COMPONENTS));
        }
        if (page == Page.TURRET_COMPONENTS) {
            button(label("racks"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.RACKS));
        }
        if (page == Page.RACKS_2) {
            button(label("racks_3"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.RACKS_3));
        }
        if (page == Page.RACKS) {
            button(label("racks_2"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.RACKS_2));
        }
        if (page == Page.DELIVERY) {
            button(label("trading"), contentX, footer, Math.min(innerWidth - 78, 160), () -> go(Page.TRADING));
        }
        var contract = active();
        displayedContract = contract == null ? null : contract.contract();
    }

    private void homeButtons() {
        int rowsY = top + panelHeight - 102;
        int width = (innerWidth - 4) / 2;
        button(label(state.kitClaimed() ? "kit_claimed" : "claim"), contentX, rowsY, innerWidth,
                () -> send(Action.CLAIM, null)).active = !state.kitClaimed();
        button(label("find"), contentX, rowsY + 23, width,
                () -> send(Action.FIND, null)).active = state.notice() != GuideNetwork.Notice.SEARCHING;
        button(label("contracts"), contentX + width + 4, rowsY + 23, width, () -> send(Action.CONTRACTS, null));
        button(label("mine"), contentX, rowsY + 46, width, () -> go(Page.MINE));
        boolean tracked = state.tracked() != null && (state.found() == null || state.tracked().equals(state.found()));
        button(label(tracked ? "stop" : "track_village"), contentX + width + 4, rowsY + 46, width,
                () -> send(tracked ? Action.STOP_VILLAGE : Action.TRACK_VILLAGE, null))
                .active = tracked || state.found() != null;
        if (state.tracked() != null && !tracked) {
            button(label("stop"), contentX, top + panelHeight - 25, 94, () -> send(Action.STOP_VILLAGE, null));
        }
    }

    private void deliveryButtons() {
        var contract = active();
        int y = top + panelHeight - 51;
        if (contract == null) {
            button(label("contracts"), contentX, y, innerWidth, () -> go(Page.HOME));
            return;
        }
        int width = (innerWidth - 4) / 2;
        button(label("track_delivery"), contentX, y, width, () -> send(Action.TRACK_DELIVERY, null));
        button(label("cancel"), contentX + width + 4, y, width, () ->
                minecraft.setScreen(new ConfirmScreen(confirmed -> {
                    minecraft.setScreen(this);
                    if (confirmed) send(Action.CANCEL_DELIVERY, contract.contract());
                }, label("cancel"), label("confirm_cancel"))));
    }

    private void go(Page next) {
        if (page == next) return;
        previous.push(page);
        page = next;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        var contract = active();
        UUID current = contract != null ? contract.contract() : null;
        if (!java.util.Objects.equals(current, displayedContract)) rebuildWidgets();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        hoveredRecipeItem = ItemStack.EMPTY;
        graphics.fill(left - 2, top - 2, left + panelWidth + 2, top + panelHeight + 2, INK);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, PANEL);
        graphics.renderOutline(left, top, panelWidth, panelHeight, PURPLE);
        graphics.fill(left + 1, top + 31, contentX - 12, top + panelHeight - 29, SIDEBAR);
        graphics.hLine(left + 10, left + panelWidth - 10, top + 30, PURPLE);
        graphics.fill(left + 10, top + 30, left + 26, top + 31, RED);
        graphics.renderItem(new ItemStack(Foom.FOOM_GUIDE.get()), left + 10, top + 7);
        graphics.drawString(font, title, left + 32, top + 12, GOLD, false);
        graphics.drawString(font, label(pageKey(page)), contentX, top + 41, TURQUOISE, false);
        int y = top + 57;
        if (page == Page.HOME) {
            Component text = state.notice() == GuideNetwork.Notice.NONE ? label("intro")
                    : label("notice." + state.notice().name().toLowerCase(Locale.ROOT));
            y = paragraph(graphics, text, y);
            if (state.found() != null && minecraft.player != null) {
                Vec3 target = Vec3.atCenterOf(state.found());
                var pos = minecraft.player.position();
                var heading = Component.translatable("foom.crystal_network.direction." + ContractClient.heading(pos, target));
                paragraph(graphics, label("found", heading, ContractClient.distanceTo(pos, target)), y + 2);
            }
            int kitX = left + panelWidth - 72;
            for (int slot = 0; slot < starterItems.size(); slot++) {
                renderRecipeSlot(graphics, starterItems.get(slot), kitX + slot * 21, top + 6, 19, mouseX, mouseY);
            }
        } else if (page == Page.MINE) {
            renderDelivery(graphics, y);
        } else if (page == Page.ASCENDED_ETHER) {
            renderUpgradeRecipes(graphics, mouseX, mouseY);
            y = paragraph(graphics, label("ascended_ether.cluster"), top + 117);
            paragraph(graphics, label("ascended_ether.crystal"), y + 6);
        } else if (page == Page.TRADING) {
            renderUpgradeRecipes(graphics, mouseX, mouseY);
        } else if (page == Page.BREEDING) {
            renderUpgradeRecipes(graphics, mouseX, mouseY);
            paragraph(graphics, label("breeding.foliage"), top + 117);
        } else if (page == Page.UPGRADES || page == Page.UPGRADES_2 || page == Page.MATERIALS
                || page == Page.TURRETS || page == Page.TURRET_COMPONENTS || page == Page.RACKS
                || page == Page.RACKS_2 || page == Page.RACKS_3) {
            renderUpgradeRecipes(graphics, mouseX, mouseY);
        } else if (!hasBreedingText() && page != Page.CRYSTAL_BUILDING && page != Page.MINERALS) {
            for (int section = 1; section <= 3; section++) {
                y = paragraph(graphics, label(pageKey(page) + "." + section), y) + 6;
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!hoveredRecipeItem.isEmpty()) {
            graphics.renderTooltip(font, hoveredRecipeItem, mouseX, mouseY);
        }
    }

    private void renderUpgradeRecipes(GuiGraphics graphics, int mouseX, int mouseY) {
        hoveredRecipeItem = ItemStack.EMPTY;
        String station = page == Page.MATERIALS || page == Page.ASCENDED_ETHER || page == Page.TRADING || page == Page.BREEDING
                ? "crafting_station.vanilla" : "crafting_station.crystal";
        graphics.drawString(font, label(station), contentX, top + 52, GOLD, false);
        int firstY = top + 62;
        if (displayedRecipes.isEmpty()) paragraph(graphics, label("recipes_unavailable"), firstY + 5);
        for (int index = 0; index < displayedRecipes.size(); index++) {
            RecipeDisplay recipe = displayedRecipes.get(index);
            int y = firstY + index * 48;
            graphics.fill(contentX - 2, y + 47, contentX + innerWidth, y + 48, PURPLE);
            for (int slot = 0; slot < recipe.ingredients().size(); slot++) {
                int x = contentX + slot % 3 * 16;
                int slotY = y + slot / 3 * 16;
                renderRecipeSlot(graphics, recipe.ingredients().get(slot), x, slotY, 16, mouseX, mouseY);
            }

            int arrowX = contentX + 52;
            int arrowY = y + 23;
            graphics.fill(arrowX, arrowY, arrowX + 8, arrowY + 2, GOLD);
            graphics.fill(arrowX + 6, arrowY - 2, arrowX + 9, arrowY + 4, GOLD);
            renderRecipeSlot(graphics, recipe.output(), contentX + 64, y + 14, 20, mouseX, mouseY);

            int textX = contentX + 88;
            int textWidth = Math.max(1, innerWidth - (textX - contentX));
            int sourceY = y + 1;
            for (var line : font.split(recipe.output().getHoverName(), textWidth)) {
                graphics.drawString(font, line, textX, sourceY, TURQUOISE, false);
                sourceY += 9;
            }
            sourceY += 2;
            for (var line : font.split(label(recipe.sourceKey()), textWidth)) {
                if (sourceY + font.lineHeight > y + 47) break;
                graphics.drawString(font, line, textX, sourceY, TEXT, false);
                sourceY += 9;
            }
        }
    }

    private void renderRecipeSlot(GuiGraphics graphics, ItemStack stack, int x, int y, int size,
                                  int mouseX, int mouseY) {
        graphics.fill(x, y, x + size, y + size, PURPLE);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, INK);
        if (!stack.isEmpty()) {
            int itemX = x + (size - 16) / 2;
            int itemY = y + (size - 16) / 2;
            graphics.renderItem(stack, itemX, itemY);
            graphics.renderItemDecorations(font, stack, itemX, itemY);
            if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size) {
                hoveredRecipeItem = stack;
            }
        }
    }

    private List<RecipeDisplay> recipes(String pageKey, String... ids) {
        if (minecraft.level == null) return List.of();
        var manager = minecraft.level.getRecipeManager();
        List<RecipeDisplay> result = new ArrayList<>();
        for (int index = 0; index < ids.length; index++) {
            var entry = manager.byKey(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, ids[index]));
            if (entry.isEmpty()) continue;
            var recipe = entry.get().value();
            int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            var ingredients = recipe.getIngredients();
            if (width < 1 || width > 3 || ingredients.size() > width * 3) continue;
            var slots = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
            for (int slot = 0; slot < ingredients.size(); slot++) {
                ItemStack[] matching = ingredients.get(slot).getItems();
                if (matching.length > 0) slots.set(slot / width * 3 + slot % width, matching[0]);
            }
            result.add(new RecipeDisplay(recipe.getResultItem(minecraft.level.registryAccess()), slots,
                    pageKey + "." + (index + 1)));
        }
        return result;
    }

    private record RecipeDisplay(ItemStack output, List<ItemStack> ingredients, String sourceKey) {}

    private void addTextPanel(Component text, int y, int footer) {
        addRenderableWidget(new FittingMultiLineTextWidget(contentX, y, innerWidth - 8,
                Math.max(1, footer - y - 5), text, font).setColor(TEXT));
    }

    private int paragraph(GuiGraphics graphics, Component text, int y) {
        for (var line : font.split(text, innerWidth)) {
            graphics.drawString(font, line, contentX, y, TEXT, false);
            y += 11;
        }
        return y;
    }

    private void renderDelivery(GuiGraphics graphics, int y) {
        var contract = active();
        if (contract == null) {
            paragraph(graphics, label(state.notice() == GuideNetwork.Notice.CANCELLED ? "notice.cancelled" : "no_delivery"), y);
            return;
        }
        var detail = contract.details();
        String level = detail.difficulty().toLowerCase(Locale.ROOT);
        y = paragraph(graphics, ContractScreen.cargoName(detail), y) + 3;
        y = paragraph(graphics, Component.translatable(level.isEmpty() ? "foom.contract.legacy"
                : "foom.contract.difficulty." + level), y);
        if (state.origin() != null) {
            Component source = state.originNumber() > 0
                    ? label("origin_named", Component.translatable("foom.crystal_network.settlement", state.originNumber()))
                    : label("origin", state.origin().getX(), state.origin().getZ());
            y = paragraph(graphics, source, y);
        }
        y = paragraph(graphics, label("target", contract.destination().getX(), contract.destination().getZ()), y);
        if (minecraft.player != null && minecraft.player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            y = paragraph(graphics, Component.translatable("foom.contract.offer_distance",
                    ContractClient.distanceTo(minecraft.player.position(), ContractClient.recipientPosition(1))), y);
        }
        y = paragraph(graphics, label("time_reward", CargoContract.formatTime(contract.remaining()), contract.reward()), y);
        paragraph(graphics, label(contract.loaded() ? "loaded" : "waiting"), y);
    }

    private Button button(Component text, int x, int y, int width, Runnable action) {
        Component shortText = font.width(text) <= width - 8 ? text
                : Component.literal(font.plainSubstrByWidth(text.getString(), width - 18) + "…");
        var builder = Button.builder(shortText, ignored -> action.run()).bounds(x, y, width, 20);
        if (shortText != text) builder.tooltip(net.minecraft.client.gui.components.Tooltip.create(text));
        return addRenderableWidget(builder.build());
    }

    private static ContractNetwork.View active() {
        var view = ContractClient.view();
        return view != null && view.marker() == ContractNetwork.Marker.RECIPIENT ? view : null;
    }

    private static String pageKey(Page page) { return page.name().toLowerCase(Locale.ROOT); }

    private boolean hasBreedingText() {
        return page == Page.BREEDING_PAIR || page == Page.BREEDING_INHERITANCE || page == Page.BREEDING_GROWTH;
    }

    private static void send(Action action, UUID contract) {
        PacketDistributor.sendToServer(new GuideNetwork.Request(action, contract));
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("foom.guide." + key, args);
    }
}
