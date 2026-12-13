package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.*;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class CompanionChecks {
    @GameTest(template="dance_floor",batch="companion_recall")
    public static void namedCompanionKeepsCargo(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"owner"),ClientInformation.createDefault());
        var stranger=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"stranger"),ClientInformation.createDefault());
        var pos=helper.absolutePos(new BlockPos(15,2,15));
        owner.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        stranger.setPos(owner.position());
        var pet=helper.spawn(Foom.CATERPILLAR.get(),5,2,5);
        pet.tame(owner);
        pet.setSegmentCounts(3,5);
        helper.assertTrue(!FoomCompanions.name(stranger,pet,"Other") && !FoomCompanions.name(owner,pet,"  ")
                && !FoomCompanions.name(owner,pet,"a\nb"),"invalid naming");
        helper.assertTrue(FoomCompanions.name(owner,pet," Искра "),"owner name");
        helper.assertTrue(pet.equipment().install(new Address(1,Point.TOP),new ItemStack(Foom.CARGO_MODULE.get())),"cargo");
        pet.equipment().cargo(1).setItem(0,new ItemStack(Items.DIAMOND,17));
        helper.assertTrue(!CompanionLanding.recall(level,stranger,pet),"wrong owner");
        helper.assertTrue(CompanionLanding.recall(level,owner,pet) && pet.distanceTo(owner)<13,"recall");
        var copy=Foom.CATERPILLAR.get().create(level);
        copy.load(pet.saveWithoutId(new CompoundTag()));
        helper.assertTrue(copy.getUUID().equals(pet.getUUID()) && copy.isOwner(owner) && copy.isCustomNameVisible()
                && "Искра".equals(copy.getName().getString()),"identity");
        var stack=copy.equipment().cargo(1).getItem(0);
        helper.assertTrue(stack.is(Items.DIAMOND) && stack.getCount()==17,"lost cargo");
        helper.succeed();
    }
}
