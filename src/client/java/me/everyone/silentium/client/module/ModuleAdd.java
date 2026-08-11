package me.everyone.silentium.client.module;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares module metadata on a {@link Module} subclass.
 * Replaces the old {@code super(name, description, category, bind, enabled)} call.
 *
 * <pre>{@code
 * @ModuleAdd(name = "AutoSprint", description = "Keeps sprint on", category = Category.MOVEMENT)
 * public final class AutoSprintModule extends Module {
 *     private final BooleanSetting example = new BooleanSetting("Example", "desc", true);
 * }
 * }</pre>
 *
 * Setting fields are auto-registered on {@link ModuleManager#register(Module)} —
 * no need for {@code addSetting(...)} (still supported for manual registration).
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ModuleAdd {
    /** Display name. Empty → class simple name without a trailing {@code Module}. */
    String name() default "";

    String description() default "";

    Category category();

    /**
     * Key bind code ({@code GLFW.GLFW_KEY_*}).
     * Default {@code -1} = unbound ({@code GLFW_KEY_UNKNOWN}).
     */
    int bind() default -1;

    /** Whether the module enables itself on first launch / default config. */
    boolean enabled() default false;

    /**
     * Lower value = higher in category list (ClickGUI / ModuleManager).
     * Default {@code 0}; use negative to pin modules like KillAura to the top.
     */
    int priority() default 0;
}
