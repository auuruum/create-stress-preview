package io.github.auuruum.stresspreview.mixin;

import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(value = RotationPropagator.class, remap = false)
public interface RotationPropagatorInvoker {
    @Invoker("getConnectedNeighbours")
    static List<KineticBlockEntity> stressPreview$getConnectedNeighbours(KineticBlockEntity be) {
        throw new AssertionError();
    }

    @Invoker("getConveyedSpeed")
    static float stressPreview$getConveyedSpeed(KineticBlockEntity from, KineticBlockEntity to) {
        throw new AssertionError();
    }
}
