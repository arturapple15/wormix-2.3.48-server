package com.wormix.offline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Игровые данные Wormix 2.3.48, извлечённые из конфигов SWF (см. analysis/extract_game_data.py).
 * Хранятся в сгенерированном классе GameData, чтобы сервер не зависел от внешних файлов
 * (важно для будущего встраивания в classes.dex APK).
 */
final class GameCatalog {

    static final class Item {
        int id;
        String kind;          // weapon / hat / artifact
        int price;            // игровая валюта
        int realprice;        // рубины
        boolean infinite;
        boolean hidden;
        int refId;
        int duration;
        int reqLevel;
        int reqScenario;
    }

    static final class Recipe {
        int id;
        int prev;
        int up;
        int level;
        int reqLevel;
        int[] reagentIds;
        int[] reagentAmounts;
    }

    static final class Cost {
        int price;
        int realprice;
        int[] reagentIds;
        int[] reagentAmounts;
    }

    static final class Family {
        int familyId;
        String kind;          // hat / artifact
        Cost craft;
        Cost remake;
        int[] prefixIds;
        String[] prefixTypes;
    }

    static final class Ach {
        int id;
        int[] thresholds;
        int[] points;
    }

    static final class BoolGroup {
        int index;
        int totalId = -1;
        int[] achIds;
    }

    static final class Award {
        int itemId;
        int level;
    }

    static final class Merc {
        int id;
        int level;
        int attack;
        int armor;
        int race;
        int hatId;
        int artifactId;
        int price;
        int realPrice;
        String name;
    }

    static final Map<Integer, Item> items = new LinkedHashMap<Integer, Item>();
    static final Map<Integer, Integer> reagentPrices = new LinkedHashMap<Integer, Integer>();
    static final Map<Integer, Recipe> recipes = new LinkedHashMap<Integer, Recipe>();
    static final Map<Integer, Family> families = new LinkedHashMap<Integer, Family>();
    static final Map<Integer, Ach> achievements = new LinkedHashMap<Integer, Ach>();
    static final Map<Integer, Integer> boolPoints = new LinkedHashMap<Integer, Integer>();
    static final List<BoolGroup> boolGroups = new ArrayList<BoolGroup>();
    static final List<Award> awards = new ArrayList<Award>();
    static final Map<Integer, Award> awardsById = new LinkedHashMap<Integer, Award>();
    static final Map<Integer, Merc> mercs = new LinkedHashMap<Integer, Merc>();
    static int boolMax = 78;
    static int maxReagentId = 50;

    private static boolean loaded = false;

    private GameCatalog() {
    }

    static synchronized void load() {
        if (loaded) {
            return;
        }
        Map<Integer, List<int[]>> prefixIds = new HashMap<Integer, List<int[]>>();
        Map<Integer, List<String>> prefixTypes = new HashMap<Integer, List<String>>();
        for (String row : GameData.ROWS) {
            if (row == null || row.length() == 0) {
                continue;
            }
            String[] c = row.split("\t", -1);
            String type = c[0];
            if ("ITEM".equals(type) && c.length >= 11) {
                Item it = new Item();
                it.id = Integer.parseInt(c[1]);
                it.kind = c[2];
                it.price = Integer.parseInt(c[3]);
                it.realprice = Integer.parseInt(c[4]);
                it.infinite = "1".equals(c[5]);
                it.hidden = "1".equals(c[6]);
                it.refId = Integer.parseInt(c[7]);
                it.duration = Integer.parseInt(c[8]);
                it.reqLevel = Integer.parseInt(c[9]);
                it.reqScenario = Integer.parseInt(c[10]);
                items.put(it.id, it);
            } else if ("REAGENT".equals(type) && c.length >= 3) {
                int id = Integer.parseInt(c[1]);
                reagentPrices.put(id, Integer.parseInt(c[2]));
                if (id > maxReagentId) {
                    maxReagentId = id;
                }
            } else if ("RECIPE".equals(type) && c.length >= 7) {
                Recipe r = new Recipe();
                r.id = Integer.parseInt(c[1]);
                r.prev = Integer.parseInt(c[2]);
                r.up = Integer.parseInt(c[3]);
                r.level = Integer.parseInt(c[4]);
                r.reqLevel = Integer.parseInt(c[5]);
                int[][] reags = parseReagents(c[6]);
                r.reagentIds = reags[0];
                r.reagentAmounts = reags[1];
                recipes.put(r.id, r);
            } else if ("FAMILY".equals(type) && c.length >= 7) {
                int fid = Integer.parseInt(c[1]);
                Family f = families.get(fid);
                if (f == null) {
                    f = new Family();
                    f.familyId = fid;
                    f.kind = c[2];
                    families.put(fid, f);
                }
                Cost cost = new Cost();
                cost.price = Integer.parseInt(c[4]);
                cost.realprice = Integer.parseInt(c[5]);
                int[][] reags = parseReagents(c[6]);
                cost.reagentIds = reags[0];
                cost.reagentAmounts = reags[1];
                if ("craft".equals(c[3])) {
                    f.craft = cost;
                } else if ("remake".equals(c[3])) {
                    f.remake = cost;
                }
            } else if ("PREFIX".equals(type) && c.length >= 4) {
                int fid = Integer.parseInt(c[1]);
                int pid = Integer.parseInt(c[2]);
                List<int[]> pl = prefixIds.get(fid);
                List<String> tl = prefixTypes.get(fid);
                if (pl == null) {
                    pl = new ArrayList<int[]>();
                    tl = new ArrayList<String>();
                    prefixIds.put(fid, pl);
                    prefixTypes.put(fid, tl);
                }
                pl.add(new int[] { pid });
                tl.add(c[3]);
            } else if ("AWARD".equals(type) && c.length >= 3) {
                Award a = new Award();
                a.itemId = Integer.parseInt(c[1]);
                a.level = Integer.parseInt(c[2]);
                awards.add(a);
                awardsById.put(a.itemId, a);
            } else if ("MERC".equals(type) && c.length >= 11) {
                Merc m = new Merc();
                m.id = Integer.parseInt(c[1]);
                m.level = Integer.parseInt(c[2]);
                m.attack = Integer.parseInt(c[3]);
                m.armor = Integer.parseInt(c[4]);
                m.race = Integer.parseInt(c[5]);
                m.hatId = Integer.parseInt(c[6]);
                m.artifactId = Integer.parseInt(c[7]);
                m.price = Integer.parseInt(c[8]);
                m.realPrice = Integer.parseInt(c[9]);
                m.name = c[10];
                mercs.put(Integer.valueOf(m.id), m);
            } else if ("ACH".equals(type) && c.length >= 4) {
                Ach a = new Ach();
                a.id = Integer.parseInt(c[1]);
                a.thresholds = parseIntCsv(c[2]);
                a.points = parseIntCsv(c[3]);
                achievements.put(a.id, a);
            } else if ("BOOLMAX".equals(type) && c.length >= 2) {
                boolMax = Integer.parseInt(c[1]);
            } else if ("BOOL".equals(type) && c.length >= 3) {
                boolPoints.put(Integer.parseInt(c[1]), Integer.parseInt(c[2]));
            } else if ("BOOLGROUP".equals(type) && c.length >= 4) {
                BoolGroup g = new BoolGroup();
                g.index = Integer.parseInt(c[1]);
                g.totalId = "-".equals(c[2]) ? -1 : Integer.parseInt(c[2]);
                g.achIds = "-".equals(c[3]) ? new int[0] : parseIntCsv(c[3]);
                boolGroups.add(g);
            }
        }
        for (Family f : families.values()) {
            List<int[]> pl = prefixIds.get(f.familyId);
            List<String> tl = prefixTypes.get(f.familyId);
            if (pl != null && tl != null) {
                f.prefixIds = new int[pl.size()];
                f.prefixTypes = new String[pl.size()];
                for (int i = 0; i < pl.size(); i++) {
                    f.prefixIds[i] = pl.get(i)[0];
                    f.prefixTypes[i] = tl.get(i);
                }
            } else {
                f.prefixIds = new int[0];
                f.prefixTypes = new String[0];
            }
        }
        loaded = true;
    }

    private static int[][] parseReagents(String csv) {
        if (csv == null || csv.length() == 0 || "-".equals(csv)) {
            return new int[][] { new int[0], new int[0] };
        }
        String[] parts = csv.split(",");
        List<int[]> list = new ArrayList<int[]>();
        for (String part : parts) {
            int colon = part.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                int id = Integer.parseInt(part.substring(0, colon).trim());
                int amt = Integer.parseInt(part.substring(colon + 1).trim());
                list.add(new int[] { id, amt });
            } catch (NumberFormatException ignored) {
            }
        }
        int[] ids = new int[list.size()];
        int[] amts = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            ids[i] = list.get(i)[0];
            amts[i] = list.get(i)[1];
        }
        return new int[][] { ids, amts };
    }

    private static int[] parseIntCsv(String csv) {
        if (csv == null || csv.trim().length() == 0) {
            return new int[0];
        }
        String[] parts = csv.split(",");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Integer.parseInt(parts[i].trim());
        }
        return out;
    }

    static Item item(int id) {
        return items.get(Integer.valueOf(id));
    }

    static int kindOf(int id) {
        Item it = items.get(Integer.valueOf(id));
        if (it != null) {
            return "weapon".equals(it.kind) ? 0 : ("hat".equals(it.kind) ? 1 : 2);
        }
        if (id < 1000) {
            return 0;
        }
        if (id < 2000) {
            return 1;
        }
        return 2;
    }

    static int reagentPrice(int reagentId) {
        Integer p = reagentPrices.get(Integer.valueOf(reagentId));
        return p == null ? 0 : p.intValue();
    }

    /**
     * Сумма заработанных очков достижений (аналог §_-IG§.§_-5i§):
     * числовые достижения (порог -> очки) + отмеченные bool-достижения (боссы и их total).
     */
    static int earnedAwardPoints(Map<Integer, Integer> values, java.util.Set<Integer> bools) {
        int sum = 0;
        for (Ach a : achievements.values()) {
            Integer vObj = values.get(Integer.valueOf(a.id));
            int v = vObj == null ? 0 : vObj.intValue();
            for (int i = 0; i < a.thresholds.length && i < a.points.length; i++) {
                if (v >= a.thresholds[i]) {
                    sum += a.points[i];
                }
            }
        }
        for (Integer bid : bools) {
            Integer pts = boolPoints.get(bid);
            if (pts != null) {
                sum += pts.intValue();
            }
        }
        return sum;
    }
}
