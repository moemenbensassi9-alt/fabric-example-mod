package com.example;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Predicate;

public class ExampleModClient implements ClientModInitializer {

    private static KeyBinding key;
    private static final KeyBinding.Category CATEGORY = KeyBinding.Category.create(Identifier.of("cartblast", "main"));

    private int step = -1;
    private int wait = 0;
    private boolean crossbowMode;
    private BlockHitResult firstHit;
    private BlockPos railPos;
    private int railSlot, cartSlot, flintSlot, weaponSlot;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cartblast.fire",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
            if (step == -1) {
                if (key.wasPressed()) start(mc);
                return;
            }
            if (wait > 0) { wait--; return; }
            run(mc);
        });
    }

    private void msg(MinecraftClient mc, String s) {
        mc.player.sendMessage(Text.literal(s), true);
    }

    private int findSlot(MinecraftClient mc, Predicate<ItemStack> p) {
        for (int i = 0; i < 9; i++) {
            if (p.test(mc.player.getInventory().getStack(i))) return i;
        }
        return -1;
    }

    private boolean hasFlame(MinecraftClient mc, ItemStack s) {
        return EnchantmentHelper.getLevel(
                mc.world.getRegistryManager()
                        .getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT)
                        .getOrThrow(Enchantments.FLAME), s) > 0;
    }

    private void start(MinecraftClient mc) {
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            msg(mc, "Chouf lel blok eli t7eb t7ot 3lih el rail");
            return;
        }
        railSlot = findSlot(mc, s -> s.isOf(Items.RAIL));
        cartSlot = findSlot(mc, s -> s.isOf(Items.TNT_MINECART));
        if (railSlot < 0 || cartSlot < 0) {
            msg(mc, "Lazem rail w TNT minecart fl hotbar");
            return;
        }
        int bow = findSlot(mc, s -> s.isOf(Items.BOW) && hasFlame(mc, s));
        int crossbow = findSlot(mc, s -> s.isOf(Items.CROSSBOW));
        flintSlot = findSlot(mc, s -> s.isOf(Items.FLINT_AND_STEEL));
        if (bow >= 0) {
            crossbowMode = false;
            weaponSlot = bow;
        } else if (crossbow >= 0 && flintSlot >= 0) {
            crossbowMode = true;
            weaponSlot = crossbow;
        } else {
            msg(mc, "Lazem bow fih Flame, wala crossbow + flint and steel");
            return;
        }
        firstHit = hit;
        railPos = hit.getBlockPos().offset(hit.getSide());
        step = 0;
        wait = 0;
    }

    private void select(MinecraftClient mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
    }

    private AbstractMinecartEntity findCart(MinecraftClient mc) {
        List<AbstractMinecartEntity> list = mc.world.getEntitiesByClass(
                AbstractMinecartEntity.class, new Box(railPos).expand(1.5), e -> true);
        return list.isEmpty() ? null : list.get(0);
    }

    private void aimAt(MinecraftClient mc, AbstractMinecartEntity cart) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d t = cart.getBoundingBox().getCenter();
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        mc.player.setYaw((float) (MathHelper.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f);
        mc.player.setPitch((float) -(MathHelper.atan2(dy, flat) * 180.0 / Math.PI));
    }

    private void finish(MinecraftClient mc) {
        mc.options.useKey.setPressed(false);
        step = -1;
    }

    private void run(MinecraftClient mc) {
        switch (step) {
            case 0 -> {
                select(mc, railSlot);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, firstHit);
                step = 1; wait = 3;
            }
            case 1 -> {
                select(mc, cartSlot);
                Vec3d p = new Vec3d(railPos.getX() + 0.5, railPos.getY() + 0.1, railPos.getZ() + 0.5);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                        new BlockHitResult(p, Direction.UP, railPos, false));
                step = 2; wait = 3;
            }
            case 2 -> {
                AbstractMinecartEntity cart = findCart(mc);
                if (cart == null) { msg(mc, "Cart ma tbaathech"); finish(mc); return; }
                if (crossbowMode) {
                    select(mc, flintSlot);
                    mc.interactionManager.interactEntity(mc.player, cart, Hand.MAIN_HAND);
                    wait = 2;
                }
                step = 3;
            }
            case 3 -> {
                AbstractMinecartEntity cart = findCart(mc);
                if (cart == null) { finish(mc); return; }
                select(mc, weaponSlot);
                aimAt(mc, cart);
                mc.options.useKey.setPressed(true);
                step = 4;
                wait = crossbowMode ? 5 : 22;
            }
            case 4 -> {
                AbstractMinecartEntity cart = findCart(mc);
                if (cart != null) aimAt(mc, cart);
                if (crossbowMode) {
                    ItemStack s = mc.player.getInventory().getStack(weaponSlot);
                    if (!CrossbowItem.isCharged(s)) { wait = 1; return; }
                    mc.options.useKey.setPressed(false);
                    step = 5; wait = 2;
                } else {
                    finish(mc);
                }
            }
            case 5 -> {
                mc.options.useKey.setPressed(true);
                step = 6; wait = 2;
            }
            default -> finish(mc);
        }
    }
			}
