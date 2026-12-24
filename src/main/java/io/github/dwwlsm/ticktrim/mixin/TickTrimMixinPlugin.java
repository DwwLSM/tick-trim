package io.github.dwwlsm.ticktrim.mixin;

import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Optional-mod mixin gate for TickTrim.
 * <p>
 * Ensures Iris shadow-pass mixins are only applied on the physical client when Iris
 * and {@code ShadowRenderingState} are present, keeping vanilla and dedicated-server
 * installs completely dependency-free.
 */
public final class TickTrimMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("TickTrim/MixinPlugin");
    private static final String IRIS_MIXIN_PREFIX = "io.github.dwwlsm.ticktrim.mixin.client.iris.";
    private static final String IRIS_SHADOW_STATE_RESOURCE = "net/irisshaders/iris/shadows/ShadowRenderingState.class";

    private static volatile boolean irisShadowMixinsActive = false;

    public static boolean isIrisShadowMixinsActive() {
        return irisShadowMixinsActive;
    }

    @Override
    public void onLoad(String mixinPackage) {
        boolean isClient = FMLLoader.getDist().isClient();
        boolean irisModPresent = isModLoaded("iris");
        boolean shadowStateClassPresent = irisModPresent && isClassResourcePresent(IRIS_SHADOW_STATE_RESOURCE);
        irisShadowMixinsActive = isClient && irisModPresent && shadowStateClassPresent;

        if (isClient) {
            if (irisShadowMixinsActive) {
                LOGGER.info("Iris detected with ShadowRenderingState: enabling TickTrim shadow-pass culling mixins.");
            } else if (irisModPresent) {
                LOGGER.warn("Iris detected but ShadowRenderingState class was not found: skipping TickTrim Iris shadow mixins.");
            } else {
                LOGGER.info("Iris not installed: TickTrim Iris shadow mixins disabled gracefully.");
            }
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.startsWith(IRIS_MIXIN_PREFIX)) {
            return irisShadowMixinsActive;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    private static boolean isModLoaded(String modId) {
        try {
            return FMLLoader.getLoadingModList() != null
                    && FMLLoader.getLoadingModList().getModFileById(modId) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isClassResourcePresent(String resourcePath) {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        if (cl != null && cl.getResource(resourcePath) != null) {
            return true;
        }
        ClassLoader own = TickTrimMixinPlugin.class.getClassLoader();
        return own != null && own.getResource(resourcePath) != null;
    }
}
