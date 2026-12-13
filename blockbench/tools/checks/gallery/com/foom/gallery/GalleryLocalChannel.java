package com.foom.gallery;

import io.netty.channel.DefaultEventLoopGroup;
import java.util.function.Supplier;
import net.minecraft.server.network.ServerConnectionListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The gallery only uses LocalServerChannel, which needs no Windows NIO socket selector. */
@Mixin(ServerConnectionListener.class)
abstract class GalleryLocalChannel {
    @Redirect(method = "startMemoryChannel", at = @At(value = "INVOKE",
            target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
    private Object galleryLocalGroup(Supplier<?> group) {
        return new DefaultEventLoopGroup(2, new com.google.common.util.concurrent.ThreadFactoryBuilder()
                .setThreadFactory(net.neoforged.fml.util.thread.SidedThreadGroups.SERVER)
                .setDaemon(true).setNameFormat("Gallery Local IO #%d").build());
    }
}
