package cn.dancingsnow.neoecoprototype1201.worldgen;

import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

/** The two registries a hand-built structure needs: its type, and the piece that writes its blocks. */
public final class ModWorldgen {
    public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, Prototype1201.MOD_ID);
    public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Prototype1201.MOD_ID);

    public static final RegistryObject<StructureType<CryotheumMeteoriteStructure>> CRYOTHEUM_METEORITE =
            STRUCTURE_TYPES.register("cryotheum_meteorite",
                    () -> () -> CryotheumMeteoriteStructure.CODEC);
    public static final RegistryObject<StructurePieceType> METEORITE_PIECE =
            STRUCTURE_PIECES.register("cryotheum_meteorite",
                    () -> (context, tag) -> new CryotheumMeteoriteStructure.MeteoritePiece(tag));

    private ModWorldgen() {
    }
}
