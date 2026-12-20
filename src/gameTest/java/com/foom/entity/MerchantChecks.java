package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.*;
import com.foom.world.MerchantHouse;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_crystals")
@PrefixGameTestTemplate(false)
public class MerchantChecks {
    @GameTest(template = "caterpillar_check", timeoutTicks = 300)
    public static void merchantStalls(GameTestHelper h) {
        var level = h.getLevel();
        // Keep the stalls above the ticking test area. Loading terrain 32 blocks
        // away does not guarantee that its entities are visible to a query yet.
        var floor = h.absolutePos(new BlockPos(4,1,4)).atY(155);
        var house = new MerchantHouse(floor);
        for (int x = (floor.getX()-10)>>4; x <= (floor.getX()+10)>>4; x++)
            for (int z = (floor.getZ()-8)>>4; z <= (floor.getZ()+8)>>4; z++) {
                level.getChunk(x,z);
                house.place(level,new BoundingBox(x*16,100,z*16,x*16+15,200,z*16+15));
            }
        var bounds = new AABB(floor).inflate(13);
        var sellers = level.getEntitiesOfClass(FoomMerchant.class,bounds);
        var pets = level.getEntitiesOfClass(Caterpillar.class,bounds);
        h.assertTrue(sellers.size()==1 && pets.size()==3,
                "Expected merchant and three animals, found "+sellers.size()+" and "+pets.size());
        var seller = sellers.getFirst();
        var buyer = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"stall-test"));
        int[] prices = {0,50,150,300};
        for (var pet : pets) {
            int tier = pet.saleTier();
            int price = prices[tier];
            h.assertTrue(price>0,"Duplicate tier");
            prices[tier] = 0;
            var saved = new CompoundTag();
            pet.saveWithoutId(saved);
            var copy = Foom.CATERPILLAR.get().create(level);
            copy.load(saved);
            h.assertTrue(copy.saleTier()==tier && copy.isNoAi() && copy.isInvulnerable()
                    && seller.getUUID().equals(copy.getPersistentData().getUUID("FoomSeller")), "Sale data lost");
            var inv = buyer.getInventory();
            inv.clearContent();
            for (int i=0; i<2; i++) {
                if (i==1) for (int left=price+5, slot=0; left>0; left-=64)
                    inv.setItem(slot++,new ItemStack(FoomEconomy.FOOM_COIN.get(),Math.min(64,left)));
                buyer.setPos(pet.position().add(0,0,-1));
                pet.mobInteract(buyer,InteractionHand.MAIN_HAND);
                buyer.setPos(seller.position().add(0,0,-1));
                seller.mobInteract(buyer,InteractionHand.MAIN_HAND);
                if (i==0) h.assertTrue(!pet.isTame() && pet.saleTier()==tier,"Free sale");
            }
            seller.mobInteract(buyer,InteractionHand.MAIN_HAND);
            h.assertTrue(pet.isTame() && buyer.getUUID().equals(pet.getOwnerUUID()) && pet.saleTier()==0
                    && !pet.isNoAi() && !pet.isInvulnerable() && TradePurchase.balance(inv)==5,"Sale failed "+tier);
        }
        h.succeed();
    }
}
