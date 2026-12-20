package com.foom.mixin;

import com.foom.world.VillageStationPiece;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(JigsawStructure.class)
abstract class VillageStationMixin {
    private static final Set<String> FOOM_VILLAGE_STYLES = Set.of("plains", "desert", "savanna", "taiga", "snowy");
    @Shadow @Final private Holder<StructureTemplatePool> startPool;

    @Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void foom$appendStation(Structure.GenerationContext context,
                                    CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
        var location = startPool.unwrapKey().map(key -> key.location()).orElse(null);
        if (location == null || !location.getNamespace().equals("minecraft")) return;
        String[] path = location.getPath().split("/");
        if (path.length != 3 || !path[0].equals("village") || !path[2].equals("town_centers")
                || !FOOM_VILLAGE_STYLES.contains(path[1])) return;
        result.setReturnValue(result.getReturnValue().map(stub -> new Structure.GenerationStub(stub.position(), target -> {
            var vanilla = stub.getPiecesBuilder();
            VillageStationPiece.append(context, stub.position(), vanilla, path[1]);
            com.foom.world.MerchantHouse.append(context, stub.position(), vanilla);
            vanilla.build().pieces().forEach(target::addPiece);
        })));
    }
}
