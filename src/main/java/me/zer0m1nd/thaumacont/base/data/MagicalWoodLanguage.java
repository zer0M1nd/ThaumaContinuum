package me.zer0m1nd.thaumacont.base.data;

import java.util.List;
import java.util.function.BiConsumer;

class MagicalWoodLanguage {
    private MagicalWoodLanguage() {}
    static void add(boolean chinese, BiConsumer<String, String> add) {
        for (String name : List.of("greatwood", "silverwood")) {
            String en = name.equals("greatwood") ? "Greatwood" : "Silverwood";
            String zh = name.equals("greatwood") ? "宏伟之木" : "银树";
            add.accept("block.thaumacontinuum." + name + "_wood", chinese ? zh + "木块" : en + " Wood");
            add.accept("block.thaumacontinuum.stripped_" + name + "_log", chinese ? "去皮" + zh + "原木" : "Stripped " + en + " Log");
            add.accept("block.thaumacontinuum.stripped_" + name + "_wood", chinese ? "去皮" + zh + "木块" : "Stripped " + en + " Wood");
            for (String[] row : new String[][] {
                    {"fence", "Fence", "栅栏"}, {"fence_gate", "Fence Gate", "栅栏门"}, {"door", "Door", "门"},
                    {"trapdoor", "Trapdoor", "活板门"}, {"button", "Button", "按钮"}, {"pressure_plate", "Pressure Plate", "压力板"},
                    {"sign", "Sign", "告示牌"}, {"wall_sign", "Wall Sign", "墙上的告示牌"},
                    {"hanging_sign", "Hanging Sign", "悬挂式告示牌"}, {"wall_hanging_sign", "Wall Hanging Sign", "墙上的悬挂式告示牌"}})
                add.accept("block.thaumacontinuum." + name + "_" + row[0], chinese ? zh + row[2] : en + " " + row[1]);
            for (String[] row : new String[][] {{"boat", "Boat", "船"}, {"chest_boat", "Boat with Chest", "运输船"}})
                for (String prefix : List.of("item", "entity"))
                    add.accept(prefix + ".thaumacontinuum." + name + "_" + row[0], chinese ? zh + row[2] : en + " " + row[1]);
            for (int slots : List.of(1, 2, 4)) {
                String size = switch (slots) { case 1 -> "1×1"; case 2 -> "1×2"; default -> "2×2"; };
                add.accept("block.functionalstorage." + name + "_" + slots, chinese ? zh + "抽屉（" + slots + " 格）" : en + " Drawer (" + size + ")");
            }
        }
        add.accept("thaumacontinuum.jei.magical_wood", chinese
                ? "四块同种原木可合成三块六面树皮的木块。用斧右击原木或木块可以去皮，木纹方向会保留。四种形态都可制成木板。"
                : "Craft four matching logs into three blocks covered in bark on every face. Use an axe on a log or wood block to strip it and keep its grain direction. All four forms craft into planks.");
    }
}
