package cn.dancingsnow.neoecoprototype1201.items;

import cn.dancingsnow.neoecoprototype1201.Prototype1201;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;

/**
 * The aluminum and aluminum-alloy armour sets made from eco's ingots, ported from 1.21.1's
 * {@code AluminumArmor}. Eco ships matching tool tiers ({@code NEToolTier.ALUMINUM}: 250 uses;
 * {@code NEToolTier.ALUMINUM_ALLOY}: 500 uses, both iron mining tier, speed 6, enchantment value 14)
 * but no armour, so the eight wearable pieces live here and share the ingots' cold blue-grey palettes.
 *
 * <p>Both sets keep enchantment value 14, iron equip sound and their respective ingot tags as both
 * the crafting ingredient and the repair material. Plain aluminum takes iron's defence distribution
 * (2/6/5/2) and durability multiplier 15; the alloy is eco's durability upgrade of aluminum - same
 * mining tier, twice the tool uses - so its armour adds one defence per piece (3/7/6/3) and doubles
 * the durability multiplier (30).
 *
 * <p>1.20.1 differences from the 1.21.1 original: {@link ArmorMaterial} is an interface rather than a
 * record with an attached {@code Layer}, the material is not a registry object, and {@code BODY} is not
 * an armour slot. Layer sprites resolve through Forge's default
 * {@code getArmorTexture}, which formats {@code getName()} as
 * {@code <name>:textures/models/armor/<name>_layer_<1|2>.png} - so {@code getName()} carries the full
 * {@code neoecoprototype1201:aluminum[_alloy]} id and the shipped layer PNGs land exactly there.
 */
public final class AluminumArmor {

    public static final TagKey<Item> ALUMINUM_INGOTS = TagKey.create(Registries.ITEM,
            new ResourceLocation("c", "ingots/aluminum"));
    public static final TagKey<Item> ALUMINUM_ALLOY_INGOTS = TagKey.create(Registries.ITEM,
            new ResourceLocation("c", "ingots/aluminum_alloy"));

    /** Vanilla's per-slot durability base; the material multiplies it by its own figure. */
    private static final Map<ArmorItem.Type, Integer> BASE_DURABILITY = Map.of(
            ArmorItem.Type.HELMET, 15,
            ArmorItem.Type.CHESTPLATE, 16,
            ArmorItem.Type.LEGGINGS, 15,
            ArmorItem.Type.BOOTS, 13);

    public static final int ENCHANTMENT_VALUE = 14;
    public static final float TOUGHNESS = 0.0F;
    public static final float KNOCKBACK_RESISTANCE = 0.0F;

    /** One set's figures, shared by its four items and its registration. */
    public record SetSpec(String prefix, TagKey<Item> ingots, int durabilityMultiplier,
                          Map<ArmorItem.Type, Integer> defense) {
    }

    private static final Map<ArmorItem.Type, Integer> ALUMINUM_DEFENSE = Map.of(
            ArmorItem.Type.HELMET, 2,
            ArmorItem.Type.CHESTPLATE, 6,
            ArmorItem.Type.LEGGINGS, 5,
            ArmorItem.Type.BOOTS, 2);

    public static final SetSpec ALUMINUM = new SetSpec("aluminum", ALUMINUM_INGOTS, 15, ALUMINUM_DEFENSE);

    private static final Map<ArmorItem.Type, Integer> ALUMINUM_ALLOY_DEFENSE = Map.of(
            ArmorItem.Type.HELMET, 3,
            ArmorItem.Type.CHESTPLATE, 7,
            ArmorItem.Type.LEGGINGS, 6,
            ArmorItem.Type.BOOTS, 3);

    public static final SetSpec ALUMINUM_ALLOY =
            new SetSpec("aluminum_alloy", ALUMINUM_ALLOY_INGOTS, 30, ALUMINUM_ALLOY_DEFENSE);

    private AluminumArmor() {
    }

    public static ArmorMaterial material(SetSpec spec) {
        Map<ArmorItem.Type, Integer> defense = Map.copyOf(spec.defense());
        return new ArmorMaterial() {
            @Override
            public int getDurabilityForType(ArmorItem.Type type) {
                return BASE_DURABILITY.getOrDefault(type, 0) * spec.durabilityMultiplier();
            }

            @Override
            public int getDefenseForType(ArmorItem.Type type) {
                return defense.getOrDefault(type, 0);
            }

            @Override
            public int getEnchantmentValue() {
                return ENCHANTMENT_VALUE;
            }

            @Override
            public SoundEvent getEquipSound() {
                return SoundEvents.ARMOR_EQUIP_IRON;
            }

            @Override
            public Ingredient getRepairIngredient() {
                return Ingredient.of(spec.ingots());
            }

            @Override
            public String getName() {
                // The full id is what Forge's default getArmorTexture formats, so the layer sprites
                // resolve to our own textures/models/armor/<prefix>_layer_<1|2>.png.
                return Prototype1201.MOD_ID + ":" + spec.prefix();
            }

            @Override
            public float getToughness() {
                return TOUGHNESS;
            }

            @Override
            public float getKnockbackResistance() {
                return KNOCKBACK_RESISTANCE;
            }
        };
    }

    public static ArmorItem piece(ArmorMaterial material, ArmorItem.Type type) {
        // 1.20.1's ArmorItem constructor fills the durability from the material itself, so the
        // properties stay plain - unlike 1.21.1, where MAX_DAMAGE moved into a component.
        return new ArmorItem(material, type, new Item.Properties());
    }
}
