package com.foom.client;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.economy.FoomMaster;
import com.foom.economy.TradePurchase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class TradeClientCheck {
    private static final String WORLD = "FOOM Trade Check";
    private static int phase;
    private static int ticks;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("foom.tradeClient")) return;
        var client = Minecraft.getInstance();
        if (phase == 0 && client.getOverlay() == null && client.screen instanceof TitleScreen) {
            phase++;
            if (client.getLevelSource().levelExists(WORLD)) {
                client.createWorldOpenFlows().openWorld(WORLD, () -> client.setScreen(new TitleScreen()));
            } else {
                var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(), WorldDataConfiguration.DEFAULT);
                client.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                        new WorldOptions(2647, false, false), WorldPresets::createNormalWorldDimensions, client.screen);
            }
        } else if (phase == 1 && client.player != null && client.screen == null) {
            if (Boolean.getBoolean("foom.tradeRestartCheck")) {
                var inventory = client.player.getInventory();
                if (TradePurchase.balance(inventory) != 19 || inventory.countItem(Foom.CARGO_MODULE.get()) != 1
                        || inventory.items.stream().noneMatch(stack -> stack.is(Items.ENCHANTED_BOOK)
                        && stack.has(DataComponents.STORED_ENCHANTMENTS))) {
                    if (++ticks < 200) return;
                    throw new AssertionError("Purchased items or remaining coins were lost after restarting the world");
                }
                phase = 7;
                System.out.println("FOOM trade restart: the cargo module, enchanted book and 19 FC survived");
                client.execute(client::stop);
                return;
            }
            phase++;
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(FoomEconomy.FOOM_COIN.get(), 64));
                var master = EntityType.VILLAGER.create(player.serverLevel());
                master.setNoAi(true);
                master.setNoGravity(true);
                master.setPos(player.position().add(0, 0, 2));
                master.setVillagerData(master.getVillagerData().setProfession(FoomMaster.PROFESSION.get()));
                player.serverLevel().addFreshEntity(master);
                player.interactOn(master, InteractionHand.MAIN_HAND);
            });
        } else if (phase == 2 && client.screen instanceof TradeScreen screen && screen.getMenu().displayed().size() == 23) {
            phase++;
            int left = (screen.width - 314) / 2;
            int top = (screen.height - 222) / 2;
            if (!screen.mouseScrolled(left + 180, top + 50, 0, -1)
                    || !screen.mouseClicked(left + 20, top + 60, 0)
                    || !screen.mouseClicked(left + 264, top + 191, 0)) {
                throw new AssertionError("Could not operate the master shop widgets");
            }
        } else if (phase == 3 && client.screen instanceof TradeScreen screen
                && screen.getMenu().status() == TradePurchase.Result.SUCCESS && screen.getMenu().balance() == 54
                && client.player.getInventory().countItem(Foom.CARGO_MODULE.get()) == 1) {
            phase++;
            Screenshot.grab(client.gameDirectory, "foom-master-trade.png", client.getMainRenderTarget(), result -> {
                System.out.println("FOOM master client: opened the shop, scrolled, filtered and bought a cargo module");
                System.out.println(result.getString());
                var server = client.getSingleplayerServer();
                var id = client.player.getUUID();
                server.execute(() -> {
                    var player = server.getPlayerList().getPlayer(id);
                    var position = player.blockPosition().east(2);
                    var terminal = FoomEconomy.CRYSTAL_TRADE_TERMINAL.get().defaultBlockState();
                    player.serverLevel().setBlockAndUpdate(position, terminal);
                    terminal.useWithoutItem(player.level(), player, new BlockHitResult(
                            Vec3.atCenterOf(position), Direction.WEST, position, false));
                });
            });
        } else if (phase == 4 && client.screen instanceof TradeScreen screen && screen.getMenu().displayed().size() == 22) {
            phase++;
            var menu = screen.getMenu();
            var categories = menu.displayed().stream().map(offer -> offer.category()).distinct().toList();
            int left = (screen.width - 314) / 2;
            int top = (screen.height - 222) / 2;
            int books = categories.indexOf("books") + 1;
            if (books <= 0 || !screen.mouseClicked(left + 20, top + 41 + books * 19, 0)
                    || !screen.mouseClicked(left + 180, top + 106, 0)
                    || !screen.mouseClicked(left + 264, top + 191, 0)) {
                throw new AssertionError("Could not operate the market widgets");
            }
        } else if (phase == 5 && client.screen instanceof TradeScreen screen
                && screen.getMenu().status() == TradePurchase.Result.NOT_ENOUGH_COINS && screen.getMenu().balance() == 54) {
            phase++;
            int left = (screen.width - 314) / 2;
            int top = (screen.height - 222) / 2;
            if (!screen.mouseClicked(left + 180, top + 47, 0) || !screen.mouseClicked(left + 264, top + 191, 0)) {
                throw new AssertionError("Could not buy Efficiency III after the declined purchase");
            }
        } else if (phase == 6 && client.screen instanceof TradeScreen screen
                && screen.getMenu().status() == TradePurchase.Result.SUCCESS && screen.getMenu().balance() == 19
                && client.player.getInventory().countItem(Items.ENCHANTED_BOOK) == 1) {
            phase++;
            Screenshot.grab(client.gameDirectory, "foom-terminal-trade.png", client.getMainRenderTarget(), result -> {
                System.out.println("FOOM market client: displayed enchanted books, rejected an unaffordable purchase and bought Efficiency III");
                System.out.println(result.getString());
                client.execute(client::stop);
            });
        }
        if (phase > 1 && phase < 7 && ++ticks > 240) {
            throw new AssertionError("Trade client timed out in phase " + phase + ", screen " + client.screen);
        }
    }
}
