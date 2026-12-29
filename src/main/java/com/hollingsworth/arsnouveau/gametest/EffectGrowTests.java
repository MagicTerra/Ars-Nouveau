package com.hollingsworth.arsnouveau.gametest;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.LivingCaster;
import com.hollingsworth.arsnouveau.common.block.BasicSpellTurret;
import com.hollingsworth.arsnouveau.common.block.tile.BasicSpellTurretTile;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectGrow;
import com.hollingsworth.arsnouveau.common.spell.method.MethodTouch;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Land claim mods judge a bonemeal by the player on the event, so Grow has to be attributed to whoever cast it.
 */
@GameTestHolder(ArsNouveau.MODID)
@PrefixGameTestTemplate(false)
public class EffectGrowTests {
    private static final BlockPos PLANT = new BlockPos(4, 2, 4);
    private static final BlockPos TURRET = PLANT.west();

    @GameTest(template = "empty10")
    public static void claimOwnerCastGrows(GameTestHelper helper) {
        plant(helper);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        whileClaimedBy(helper, owner.getUUID(), () -> cast(helper, owner));
        assertGrown(helper, true);
    }

    @GameTest(template = "empty10")
    public static void visitorCastInClaimIsRefused(GameTestHelper helper) {
        plant(helper);
        Player visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        whileClaimedBy(helper, UUID.randomUUID(), () -> cast(helper, visitor));
        assertGrown(helper, false);
    }

    @GameTest(template = "empty10")
    public static void offlineClaimOwnersTurretGrows(GameTestHelper helper) {
        plant(helper);
        UUID owner = UUID.randomUUID();
        whileClaimedBy(helper, owner, () -> shootTurret(helper, owner));
        assertGrown(helper, true);
    }

    @GameTest(template = "empty10")
    public static void visitorsTurretInClaimIsRefused(GameTestHelper helper) {
        plant(helper);
        whileClaimedBy(helper, UUID.randomUUID(), () -> shootTurret(helper, UUID.randomUUID()));
        assertGrown(helper, false);
    }

    @GameTest(template = "empty10")
    public static void ownerlessTurretInClaimIsRefused(GameTestHelper helper) {
        plant(helper);
        whileClaimedBy(helper, UUID.randomUUID(), () -> shootTurret(helper, null));
        assertGrown(helper, false);
    }

    @GameTest(template = "empty10")
    public static void castOutsideClaimsGrows(GameTestHelper helper) {
        plant(helper);
        cast(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        assertGrown(helper, true);
    }

    @GameTest(template = "empty10")
    public static void ownerlessTurretOutsideClaimsGrows(GameTestHelper helper) {
        plant(helper);
        shootTurret(helper, null);
        assertGrown(helper, true);
    }

    private static void plant(GameTestHelper helper) {
        helper.setBlock(PLANT.below(), Blocks.GRASS_BLOCK);
        helper.setBlock(PLANT, Blocks.SWEET_BERRY_BUSH);
    }

    private static void assertGrown(GameTestHelper helper, boolean grown) {
        helper.assertBlockState(PLANT, state -> state.is(Blocks.SWEET_BERRY_BUSH)
                && state.getValue(SweetBerryBushBlock.AGE) > 0 == grown, () -> grown ? "Grow did nothing" : "Grow was not refused");
        helper.succeed();
    }

    private static void cast(GameTestHelper helper, Player caster) {
        Spell spell = new Spell(MethodTouch.INSTANCE, EffectGrow.INSTANCE);
        SpellContext context = new SpellContext(helper.getLevel(), spell, caster, LivingCaster.from(caster));
        BlockPos pos = helper.absolutePos(PLANT);
        new SpellResolver(context).onResolveEffect(helper.getLevel(), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static void shootTurret(GameTestHelper helper, @Nullable UUID owner) {
        helper.setBlock(TURRET.below(), BlockRegistry.CREATIVE_SOURCE_JAR.get());
        helper.setBlock(TURRET, BlockRegistry.BASIC_SPELL_TURRET.get().defaultBlockState().setValue(BasicSpellTurret.FACING, Direction.EAST));
        BasicSpellTurretTile turret = helper.getBlockEntity(TURRET);
        turret.setSpell(new Spell(MethodTouch.INSTANCE, EffectGrow.INSTANCE));
        turret.setPlayer(owner);
        turret.shootSpell();
    }

    /**
     * Refuses changes to the plant by anyone but the owner. Limited to this test's plant because the event bus is
     * shared by every test running in the same server.
     */
    private static void whileClaimedBy(GameTestHelper helper, UUID owner, Runnable action) {
        BlockPos claimed = helper.absolutePos(PLANT);
        Consumer<BlockEvent.BreakEvent> refuseBreak = event -> {
            if (event.getPos().equals(claimed) && !event.getPlayer().getUUID().equals(owner)) {
                event.setCanceled(true);
            }
        };
        Consumer<BonemealEvent> refuseBonemeal = event -> {
            if (event.getPos().equals(claimed) && (event.getPlayer() == null || !event.getPlayer().getUUID().equals(owner))) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, refuseBreak);
        NeoForge.EVENT_BUS.addListener(BonemealEvent.class, refuseBonemeal);
        try {
            action.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(refuseBreak);
            NeoForge.EVENT_BUS.unregister(refuseBonemeal);
        }
    }
}
