package com.wormix.offline;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

/**
 * Минимальный локальный сервер Wormix Offline 2.3.48 (main HTTP + achieve HTTP).
 *
 * Запуск:
 *   java -cp build/classes com.wormix.offline.OfflineServer [--host 0.0.0.0] [--port 18080]
 *
 * Реализовано для первого теста: LoginByProfileStringId -> EnterAccount,
 * client.StartBattle -> StartBattleResult, EndBattle -> EndBattleResult,
 * Ping -> Pong, основные achieve-ответы-заглушки.
 */
public final class OfflineServer {

    // Рантайм-ключ MD5: §_-w1§.§_-ps§ перезаписывается в Singletons.init()
    // значением flashVars.secretKey из §_-Gd§.§_-m17§.
    private static final String MD5_KEY = "Uzg4IbZnpskiY73hqnjkPsnRY03H";
    private static final String SESSION_KEY = "offline-session-0001";
    private static final String ACHIEVE_SESSION = "offline-achieve-0001";
    private static final int PROFILE_ID = 10001;
    private static final int RACE_BOXER = 2; // §_-sC§.chars: id=2, configName="boxer"
    // Покупаемые расы (config.§_-sC§.chars): {id, price (фузы), realprice (рубины), requiredLevel}.
    // id 0/1 — служебные/недоступные для покупки; в RaceRoom доступны 2..8.
    private static final int[][] RACES = {
            {2, 300, 3, 1},      // boxer
            {3, 2000, 20, 10},   // demon
            {4, 1600, 16, 8},    // rabbit
            {5, 1200, 12, 8},    // zombie
            {6, 2500, 25, 12},   // cat
            {7, 2600, 26, 14},   // dragon
            {8, 3000, 30, 16}    // bot (robot)
    };
    private static final int HAT_FARMER = 1003;
    private static final int ARTIFACT_WOODEN_SHIELD = 2001;
    private static final int WEAPON_BAZOOKA = 1;

    // §_-S28§: exp, необходимый для перехода с уровня i на i+1 (индексы 1..30).
    private static final int MAX_LEVEL = 30;
    private static final int[] LEVEL_EXP = {
            0, 20, 40, 70, 100, 130, 160, 190, 220, 250,
            280, 310, 340, 370, 400, 430, 470, 510, 550, 590,
            630, 670, 710, 750, 790, 830, 930, 1030, 1130, 1230, 1330
    };
    private static final int LEVEL_UP_MONEY_REWARD = 150; // §_-Y0§.§_-Tr§
    // §_-02p§.§_-b1x§: награды-оружие за новый уровень (пары id, количество); индекс — новый уровень.
    // Клиент показывает их в LevelUpDialog и добавляет в рюкзак (BattleController.§_-oK§/§_-9m§),
    // но серверу не отправляет — поэтому сервер выдаёт и сохраняет их сам при повышении уровня.
    private static final int[][] LEVEL_UP_REWARD_WEAPONS = {
            {}, // 0 (не используется)
            {}, // 1
            {35, 3, 11, 2, 14, 1}, // 2
            {35, 2, 26, 1, 29, 2, 44, 2}, // 3
            {34, 4, 16, 3, 38, 2, 40, 2}, // 4
            {34, 4, 39, 4, 45, 3, 10, 2}, // 5
            {26, 1, 11, 2, 38, 2, 53, 2}, // 6
            {49, 8, 23, 2, 33, 2, 27, 1}, // 7
            {34, 4, 44, 2, 10, 2, 51, 1, 57, 1}, // 8
            {49, 8, 54, 2, 66, 2, 43, 1}, // 9
            {42, 4, 52, 2, 46, 2, 33, 3}, // 10
            {49, 8, 48, 2, 55, 3, 28, 1}, // 11
            {42, 3, 63, 3, 53, 3}, // 12
            {50, 3, 42, 3, 56, 2}, // 13
            {52, 3, 23, 3, 51, 1}, // 14
            {41, 2, 26, 1, 27, 1}, // 15
            {32, 2, 46, 3}, // 16
            {60, 3, 58, 2}, // 17
            {30, 3, 37, 3}, // 18
            {51, 1}, // 19
            {57, 2, 41, 2}, // 20
            {47, 3}, // 21
            {24, 1}, // 22
            {48, 4}, // 23
            {32, 3}, // 24
            {36, 2}, // 25
            {64, 3}, // 26
            {67, 3}, // 27
            {67, 1, 64, 1, 63, 3, 62, 3}, // 28
            {67, 1, 64, 1, 48, 2, 41, 2}, // 29
            {67, 1, 57, 2, 28, 2} // 30
    };
    // §_-915§.§_-r3§(-1): бесплатный наёмник, которого клиент добавляет в команду на 5 уровне.
    private static final int FREE_LEVEL5_MERC_ID = -1;

    private static final Map<Integer, String> CMD_NAMES = new HashMap<Integer, String>();
    static {
        CMD_NAMES.put(3, "BuyShopItems");
        CMD_NAMES.put(6, "client.StartBattle");
        CMD_NAMES.put(12, "AddToGroup");
        CMD_NAMES.put(13, "RemoveFromGroup");
        CMD_NAMES.put(16, "Ping");
        CMD_NAMES.put(20, "LoginByProfileStringId");
        CMD_NAMES.put(14, "DistributePoints");
        CMD_NAMES.put(15, "ResetParameters");
        CMD_NAMES.put(22, "ReorderGroup");
        CMD_NAMES.put(25, "SelectStuff");
        CMD_NAMES.put(36, "BuyRace");
        CMD_NAMES.put(49, "BuyReactionRate");
        CMD_NAMES.put(57, "SyncInvestedAwardPoints");
        CMD_NAMES.put(60, "Disconnect");
        CMD_NAMES.put(84, "EndBattle");
        CMD_NAMES.put(86, "UpgradeWeapon");
        CMD_NAMES.put(87, "CheatDetected");
        CMD_NAMES.put(88, "DowngradeWeapon");
        CMD_NAMES.put(93, "GetFriendsForBoss");
        CMD_NAMES.put(99, "AssembleEquip");
        CMD_NAMES.put(104, "SetName");
        CMD_NAMES.put(103, "GoogleValidateInappPurchase");
        CMD_NAMES.put(133, "GetDividend");
        CMD_NAMES.put(134, "DesyncLog");
        CMD_NAMES.put(138, "CrashLog");
        CMD_NAMES.put(200, "RegisterForNotify");
        CMD_NAMES.put(201, "NotifyProfile");
        CMD_NAMES.put(202, "SetLocale");
        CMD_NAMES.put(3001, "AchieveLogin");
        CMD_NAMES.put(3002, "GetAchievements");
        CMD_NAMES.put(3003, "IncreaseAchievements");
        CMD_NAMES.put(3005, "ChooseBonusItem");
        CMD_NAMES.put(3010, "BuyResetBonusItems");
        CMD_NAMES.put(5, "GetProfiles");
        CMD_NAMES.put(19, "GetRating");
        CMD_NAMES.put(18, "GetFriendListPage");
        CMD_NAMES.put(10018, "GetFriendListPageResult");
        CMD_NAMES.put(10094, "AwardGrantedMessage");
        // PvP/co-op socket (TCP)
        CMD_NAMES.put(1001, "CreateBattleRequest");
        CMD_NAMES.put(1002, "JoinToBattle");
        CMD_NAMES.put(1003, "RejectBattleOffer");
        CMD_NAMES.put(1004, "CancelBattle");
        CMD_NAMES.put(1006, "PvpDropPlayer");
        CMD_NAMES.put(1007, "PvpActionEx");
        CMD_NAMES.put(1008, "WidenSearch");
        CMD_NAMES.put(1014, "PvpEndTurn");
        CMD_NAMES.put(1015, "ReconnectToBattle");
        CMD_NAMES.put(1016, "PvpRetryCommandRequestServer");
        CMD_NAMES.put(1017, "PvpEndTurnResponse");
        CMD_NAMES.put(1018, "PvpRetryCommandRequestClient");
        CMD_NAMES.put(1019, "PvpStartTurn");
        CMD_NAMES.put(1021, "PvpEndBattle");
        CMD_NAMES.put(1023, "ReadyForBattle");
        CMD_NAMES.put(2001, "pvp.ex.StartBattle");
        CMD_NAMES.put(2002, "CallToBattle");
        CMD_NAMES.put(2003, "BattleCreationFailure");
        CMD_NAMES.put(2004, "BattleLoginError");
        CMD_NAMES.put(2006, "BattleCreated");
        CMD_NAMES.put(2021, "PvpSystemMessage");
        CMD_NAMES.put(17, "PvpChatMessage");
        CMD_NAMES.put(81, "SearchTheHouse");
        CMD_NAMES.put(107, "GetDailyBonus");
        CMD_NAMES.put(708, "GetArena");
        CMD_NAMES.put(1022, "ReorderGroupResult");
        CMD_NAMES.put(10003, "ShopResult");
        CMD_NAMES.put(10004, "ArenaResult");
        CMD_NAMES.put(10013, "AddToGroupResult");
        CMD_NAMES.put(10014, "RemoveFromGroupResult");
        CMD_NAMES.put(10005, "ProfilesResult");
        CMD_NAMES.put(10015, "DistributePointsResult");
        CMD_NAMES.put(10016, "ResetParametersResult");
        CMD_NAMES.put(10017, "Pong");
        CMD_NAMES.put(10019, "GetRatingResult");
        CMD_NAMES.put(10001, "EnterAccount");
        CMD_NAMES.put(10006, "StartBattleResult");
        CMD_NAMES.put(10022, "SelectStuffResult");
        CMD_NAMES.put(10037, "BuyReactionRateResult");
        CMD_NAMES.put(10041, "SyncInvestedAwardPointsResult");
        CMD_NAMES.put(10086, "UpgradeWeaponResult");
        CMD_NAMES.put(10088, "DowngradeWeaponResult");
        CMD_NAMES.put(10099, "AssembleEquipResult");
        CMD_NAMES.put(10103, "SetNameResult");
        CMD_NAMES.put(10121, "EndBattleResult");
        CMD_NAMES.put(10020, "VerifyPaymentResult");
        CMD_NAMES.put(10130, "BuyVipResult");
        CMD_NAMES.put(10132, "OpenDepositResult");
        CMD_NAMES.put(10133, "GetDividendResult");
        CMD_NAMES.put(1093, "GetFriendsForBossResult");
        CMD_NAMES.put(13001, "AchieveLoginSuccess");
        CMD_NAMES.put(13003, "GetAchievementsResult");
        CMD_NAMES.put(13004, "IncreaseAchievementResult");
        CMD_NAMES.put(13006, "ChooseBonusItemResult");
        CMD_NAMES.put(13010, "BuyResetBonusItemsResult");
    }

    private static final int SHOP_SUCCESS = 0;
    private static final int SHOP_ERROR = 1;
    private static final int SHOP_MIN_REQUIREMENTS = 2;
    private static final int SHOP_NOT_ENOUGH_MONEY = 3;

    private static final int MONEY_TYPE_REAL = 0;   // §_-h1H§.§_-f1j§
    private static final int MONEY_TYPE_INGAME = 1; // §_-h1H§.§_-Q2p§

    private static final int DOWNGRADE_REAL_MONEY_COST = 5;   // §_-c0§.§_-01t§
    private static final int RESET_AWARDS_REAL_MONEY_COST = 10; // §_-fx§.§_-Lv§
    private static final int AWARD_POINTS_PER_ITEM = 1000;    // §_-2j§.§_-S2Z§
    private static final double DOWNGRADE_REFUND_RATIO = 0.8; // §_-c0§.§_-k1u§

    private static final Object STATE_LOCK = new Object();
    private static int nextBattleId = 100;
    private static volatile PrintWriter logWriter = null;
    private static String profilePath = "profile.properties";
    // Сокеты сервера и флаг остановки (для корректного выхода из игры в APK: сохранить профиль и закрыть порты).
    private static volatile ServerSocket gHttpServerSocket = null;
    private static volatile ServerSocket gPvpServerSocket = null;
    private static volatile ServerSocket gPolicyServerSocket = null;
    private static volatile boolean gShuttingDown = false;
    private static boolean gShutdownDone = false;

    // Состояние локального профиля (сохраняется в profile.properties).
    private static int pId = PROFILE_ID;
    private static int pMoney = 5000;
    private static int pRealMoney = 50;
    private static int pRating = 0;
    private static int pLevel = 1;
    private static int pExperience = 0;
    private static int pCurSoloMissionId = 0;
    private static int pCurCooperativeMissionId = 0;
    private static int pHatId = HAT_FARMER;
    private static int pArtifactId = ARTIFACT_WOODEN_SHIELD;
    private static int pRaceId = RACE_BOXER;
    // Базовые (распределяемые) характеристики. В клиенте свободные очки = level*2 - attack - armor
    // (§_-t1W§.§_-x1b§), а сброс параметров (§_-Tp§) обнуляет armor/attack, поэтому база — 0/0.
    private static int pArmor = 0;
    private static int pAttack = 0;
    private static int pReaction = 0;
    private static int pRenameActs = 127; // бесплатные смены ника (renameAct в EnterAccount/SetNameResult)
    // Ежедневные награды дневных лидербордов (§_-Yw§/RatingTabToday, таблица §_-OI§):
    // 1-е место в каждой категории (типы 0,1,2,3,4,7) — соответствующая ELITE-шапка.
    private static final int[] DAILY_RATING_HATS_PLACE1 = { 1083, 1090, 1094, 1101, 1113, 1087 };
    private static final int RATING_AWARD_MIN = 500; // §_-o1l§.§_-71N§
    private static long pLastRatingAwardDay = Long.MIN_VALUE;
    // §_-jh§.BADGE = 50 — реагент «Эмблема Вормикс» (craft_ru: BADGE = "Эмблема Вормикс").
    private static final int REAGENT_WORMIX_BADGE = 50;
    // Материалы-реагенты для крафта (все, кроме эмблемы 50) — выдаются за перепрохождение пройденных боссов.
    private static final int[] BONUS_REAGENT_IDS = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
            20, 21, 22, 23, 24, 25, 26,
            40, 41, 42, 43, 44
    };
    private static String pName = "Player";
    // Идентификация устройства (LoginByProfileStringId.id) и ключ сессии профиля
    // (у основного профиля остаётся SESSION_KEY для совместимости с тестами).
    private static String pLoginId = "";
    private static String pSessionKey = SESSION_KEY;
    // Бесплатные донат-покупки: VIP-подписка (unix-время окончания, сек) и вклады (до 5 штук).
    private static int pVipExpiryTime = 0;
    private static final ArrayList<DepositData> pDeposits = new ArrayList<DepositData>();
    private static final int MAX_DEPOSITS = 5;
    private static long gPaymentSeq = 1L;

    /** Вклад: 5 ежедневных выплат (последняя с бонусом). progress — индекс следующей выплаты. */
    private static final class DepositData {
        int moneyType;              // 0 — рубины, 1 — фузы
        int[] dividendsByDays = new int[5];
        int startDate;              // unix-время открытия, сек
        int progress;               // 1..4 после первой выплаты, 5 = завершён
        int todayDividend;          // доступно к получению сегодня (0 — ещё нет)
        long lastCollectDay;        // epoch day последней выплаты
    }

    // Инвентарь и прогресс (сериализуются в profile.properties).
    // Оружие: id -> количество (-1 = бесконечное/улучшенное, >0 = расходуемое).
    private static final LinkedHashMap<Integer, Integer> pWeapons = new LinkedHashMap<Integer, Integer>();
    // Список id рецептов, по которым улучшено оружие (поле recipes в UserProfileStructure).
    private static final ArrayList<Integer> pRecipes = new ArrayList<Integer>();
    // Шапки/артефакты (включая крафтовые), id из диапазона >= 1000.
    private static final LinkedHashSet<Integer> pStuff = new LinkedHashSet<Integer>();
    // Реагенты: индекс = id реагента (0..50), значение = количество.
    private static int[] pReagentInv = new int[64];
    // Достижения: id -> значение (числовые достижения и статистика).
    private static final LinkedHashMap<Integer, Integer> pAchValues = new LinkedHashMap<Integer, Integer>();
    // Выполненные bool-достижения (боссы): id.
    private static final LinkedHashSet<Integer> pAchBools = new LinkedHashSet<Integer>();
    // Потраченные очки наград (число выбранных наград).
    private static int pInvestedAwardPoints = 0;

    // Нанятые в команду боты/наёмники (кроме самого игрока).
    private static final class TeamMember {
        int id;        // id наёмника из §_-O1E§ (отрицательный)
        int type;      // §_-Y1i§: 4 = §_-9p§ (бот)
        boolean active;
        int hatId;      // 0 = стандартная шапка наёмника из GameCatalog.Merc
        int artifactId; // 0 = стандартный артефакт наёмника из GameCatalog.Merc
    }
    private static final ArrayList<TeamMember> pTeam = new ArrayList<TeamMember>();

    private static final Random RANDOM = new Random();

    // ------------------------------------------------------------------
    // Мультипрофиль (LAN): каждый устройство получает свой профиль.
    // Основной профиль — profile.properties (id 10001, SESSION_KEY).
    // Дополнительные — profiles/<id>.properties (id 10002+, свой sessionKey).
    // Рабочие static-поля p* выше — это «текущий привязанный профиль»:
    // на время обработки запроса/боя состояние копируется из ProfileData в p*
    // и обратно (bindProfile/unbindProfile) под общим STATE_LOCK.
    // ------------------------------------------------------------------
    private static final class ProfileData {
        int id = PROFILE_ID;
        int money = 5000;
        int realMoney = 50;
        int rating = 0;
        int level = 1;
        int experience = 0;
        int curSoloMissionId = 0;
        int curCooperativeMissionId = 0;
        int hatId = HAT_FARMER;
        int artifactId = ARTIFACT_WOODEN_SHIELD;
        int raceId = RACE_BOXER;
        int armor = 0;
        int attack = 0;
        int reaction = 0;
        int renameActs = 127;
        int vipExpiryTime = 0;
        ArrayList<DepositData> deposits = new ArrayList<DepositData>();
        long lastRatingAwardDay = Long.MIN_VALUE;
        String name = "Player";
        String loginId = "";
        String sessionKey = SESSION_KEY;
        String profileFile = "";
        LinkedHashMap<Integer, Integer> weapons = new LinkedHashMap<Integer, Integer>();
        ArrayList<Integer> recipes = new ArrayList<Integer>();
        LinkedHashSet<Integer> stuff = new LinkedHashSet<Integer>();
        int[] reagentInv = new int[64];
        LinkedHashMap<Integer, Integer> achValues = new LinkedHashMap<Integer, Integer>();
        LinkedHashSet<Integer> achBools = new LinkedHashSet<Integer>();
        int investedAwardPoints = 0;
        ArrayList<TeamMember> team = new ArrayList<TeamMember>();
        boolean primary = false;
        long lastSeen = 0L;
        final ArrayDeque<byte[]> pendingFrames = new ArrayDeque<byte[]>();
        // Последние выданные супербоссы (для сопоставления missionIds/mapId -> сложность).
        long lastHeroicDay = Long.MIN_VALUE;
        int lastHeroicSolo = Integer.MIN_VALUE;
        int[][] lastHeroicCombos = null;
        int[] lastHeroicMaps = null;
    }

    private static final ArrayList<ProfileData> gProfiles = new ArrayList<ProfileData>();
    private static final Map<String, ProfileData> gLoginToProfile = new HashMap<String, ProfileData>();
    private static final Map<String, ProfileData> gIpToProfile = new HashMap<String, ProfileData>();
    private static ProfileData gPrimary = null;
    private static ProfileData gBound = null;
    private static String gPrimaryProfilePath = "profile.properties";

    private static void resetWorkingDefaults() {
        pId = PROFILE_ID;
        pMoney = 5000;
        pRealMoney = 50;
        pRating = 0;
        pLevel = 1;
        pExperience = 0;
        pCurSoloMissionId = 0;
        pCurCooperativeMissionId = 0;
        pHatId = HAT_FARMER;
        pArtifactId = ARTIFACT_WOODEN_SHIELD;
        pRaceId = RACE_BOXER;
        pArmor = 0;
        pAttack = 0;
        pReaction = 0;
        pRenameActs = 127;
        pVipExpiryTime = 0;
        pDeposits.clear();
        pLastRatingAwardDay = Long.MIN_VALUE;
        pName = "Player";
        pLoginId = "";
        pSessionKey = SESSION_KEY;
        pWeapons.clear();
        pRecipes.clear();
        pStuff.clear();
        pReagentInv = new int[Math.max(64, GameCatalog.maxReagentId + 1)];
        pAchValues.clear();
        pAchBools.clear();
        pInvestedAwardPoints = 0;
        pTeam.clear();
        initDefaultProfileIfNeeded();
    }

    private static void copyWorkingTo(ProfileData d) {
        d.id = pId;
        d.money = pMoney;
        d.realMoney = pRealMoney;
        d.rating = pRating;
        d.level = pLevel;
        d.experience = pExperience;
        d.curSoloMissionId = pCurSoloMissionId;
        d.curCooperativeMissionId = pCurCooperativeMissionId;
        d.hatId = pHatId;
        d.artifactId = pArtifactId;
        d.raceId = pRaceId;
        d.armor = pArmor;
        d.attack = pAttack;
        d.reaction = pReaction;
        d.renameActs = pRenameActs;
        d.vipExpiryTime = pVipExpiryTime;
        d.deposits = copyDeposits(pDeposits);
        d.lastRatingAwardDay = pLastRatingAwardDay;
        d.name = pName == null ? "Player" : pName;
        d.loginId = pLoginId == null ? "" : pLoginId;
        d.sessionKey = pSessionKey == null ? SESSION_KEY : pSessionKey;
        d.weapons = new LinkedHashMap<Integer, Integer>(pWeapons);
        d.recipes = new ArrayList<Integer>(pRecipes);
        d.stuff = new LinkedHashSet<Integer>(pStuff);
        d.reagentInv = pReagentInv == null ? new int[64] : pReagentInv.clone();
        d.achValues = new LinkedHashMap<Integer, Integer>(pAchValues);
        d.achBools = new LinkedHashSet<Integer>(pAchBools);
        d.investedAwardPoints = pInvestedAwardPoints;
        ArrayList<TeamMember> tc = new ArrayList<TeamMember>();
        for (TeamMember tm : pTeam) {
            TeamMember c = new TeamMember();
            c.id = tm.id;
            c.type = tm.type;
            c.active = tm.active;
            c.hatId = tm.hatId;
            c.artifactId = tm.artifactId;
            tc.add(c);
        }
        d.team = tc;
    }

    private static void copyProfileToWorking(ProfileData d) {
        pId = d.id;
        pMoney = d.money;
        pRealMoney = d.realMoney;
        pRating = d.rating;
        pLevel = d.level;
        pExperience = d.experience;
        pCurSoloMissionId = d.curSoloMissionId;
        pCurCooperativeMissionId = d.curCooperativeMissionId;
        pHatId = d.hatId;
        pArtifactId = d.artifactId;
        pRaceId = d.raceId;
        pArmor = d.armor;
        pAttack = d.attack;
        pReaction = d.reaction;
        pRenameActs = d.renameActs;
        pVipExpiryTime = d.vipExpiryTime;
        pDeposits.clear();
        pDeposits.addAll(copyDeposits(d.deposits));
        pLastRatingAwardDay = d.lastRatingAwardDay;
        pName = d.name;
        pLoginId = d.loginId == null ? "" : d.loginId;
        pSessionKey = d.sessionKey == null ? SESSION_KEY : d.sessionKey;
        pWeapons.clear();
        pWeapons.putAll(d.weapons);
        pRecipes.clear();
        pRecipes.addAll(d.recipes);
        pStuff.clear();
        pStuff.addAll(d.stuff);
        pReagentInv = d.reagentInv == null ? new int[Math.max(64, GameCatalog.maxReagentId + 1)] : d.reagentInv.clone();
        pAchValues.clear();
        pAchValues.putAll(d.achValues);
        pAchBools.clear();
        pAchBools.addAll(d.achBools);
        pInvestedAwardPoints = d.investedAwardPoints;
        pTeam.clear();
        for (TeamMember tm : d.team) {
            TeamMember c = new TeamMember();
            c.id = tm.id;
            c.type = tm.type;
            c.active = tm.active;
            c.hatId = tm.hatId;
            c.artifactId = tm.artifactId;
            pTeam.add(c);
        }
    }

    // ------------------------------------------------------------------
    // Донат-покупки (бесплатные): товары, VIP, вклады
    // ------------------------------------------------------------------

    private static final int PAY_KIND_UNKNOWN = 0;
    private static final int PAY_KIND_CURRENCY = 1;
    private static final int PAY_KIND_DEPOSIT = 2;
    private static final int PAY_KIND_VIP = 3;
    private static final int PAY_KIND_RENAME = 4;
    private static final int PAY_KIND_STICKER = 5;
    private static final int PAY_DAYS_VIP7 = 7;
    private static final int PAY_DAYS_VIP30 = 30;

    private static final class PayProduct {
        int kind = PAY_KIND_UNKNOWN;
        int moneyType = MONEY_TYPE_REAL; // 0 — рубины, 1 — фузы
        int count;                       // базовое количество (для вклада — вся сумма за 5 дней)
        int bonus;                       // бонус (для вклада — к последнему дню)
        int days;                        // VIP: длительность в днях
    }

    private static final Map<String, PayProduct> PAY_PRODUCTS = new HashMap<String, PayProduct>();

    static {
        // Рубины (Android-имена §_-q1z§§_-82X§ и iOS-алиасы §_-a14§).
        putPayCurrency(new String[] { "new_ruby5", "instant_r_1" }, MONEY_TYPE_REAL, 5, 0);
        putPayCurrency(new String[] { "new_ruby10", "instant_r_2" }, MONEY_TYPE_REAL, 10, 1);
        putPayCurrency(new String[] { "new_ruby27", "instant_r_5" }, MONEY_TYPE_REAL, 25, 5);
        putPayCurrency(new String[] { "new_ruby55", "instant_r_10" }, MONEY_TYPE_REAL, 50, 15);
        putPayCurrency(new String[] { "new_ruby112", "instant_r_20" }, MONEY_TYPE_REAL, 100, 40);
        putPayCurrency(new String[] { "new_ruby285", "instant_r_45" }, MONEY_TYPE_REAL, 250, 125);
        putPayCurrency(new String[] { "new_ruby600", "instant_r_75_1" }, MONEY_TYPE_REAL, 500, 300);
        // Фузы.
        putPayCurrency(new String[] { "new_fuzy500", "instant_f_1" }, MONEY_TYPE_INGAME, 500, 0);
        putPayCurrency(new String[] { "new_fuzy1000", "instant_f_2" }, MONEY_TYPE_INGAME, 1000, 100);
        putPayCurrency(new String[] { "new_fuzy2700", "instant_f_5" }, MONEY_TYPE_INGAME, 2500, 500);
        putPayCurrency(new String[] { "new_fuzy5500", "instant_f_10" }, MONEY_TYPE_INGAME, 5000, 1500);
        putPayCurrency(new String[] { "new_fuzy11200", "instant_f_20" }, MONEY_TYPE_INGAME, 10000, 4000);
        putPayCurrency(new String[] { "new_fuzy28500", "instant_f_45" }, MONEY_TYPE_INGAME, 25000, 12500);
        putPayCurrency(new String[] { "new_fuzy60000", "instant_f_75" }, MONEY_TYPE_INGAME, 50000, 30000);
        // Вклады на 5 дней (count — общая сумма, bonus — к последнему дню).
        putPayDeposit(new String[] { "daily_ruby10", "daily_r_1" }, MONEY_TYPE_REAL, 10, 0);
        putPayDeposit(new String[] { "daily_ruby20", "daily_r_2" }, MONEY_TYPE_REAL, 20, 0);
        putPayDeposit(new String[] { "daily_ruby50", "daily_r_5" }, MONEY_TYPE_REAL, 50, 0);
        putPayDeposit(new String[] { "daily_ruby105", "daily_r_10" }, MONEY_TYPE_REAL, 100, 5);
        putPayDeposit(new String[] { "daily_ruby220", "daily_r_20" }, MONEY_TYPE_REAL, 200, 20);
        putPayDeposit(new String[] { "daily_fuzy1000", "daily_f_1" }, MONEY_TYPE_INGAME, 1000, 0);
        putPayDeposit(new String[] { "daily_fuzy2000", "daily_f_2" }, MONEY_TYPE_INGAME, 2000, 0);
        putPayDeposit(new String[] { "daily_fuzy5000", "daily_f_5" }, MONEY_TYPE_INGAME, 5000, 0);
        putPayDeposit(new String[] { "daily_fuzy10500", "daily_f_10" }, MONEY_TYPE_INGAME, 10000, 500);
        putPayDeposit(new String[] { "daily_fuzy22000", "daily_f_20" }, MONEY_TYPE_INGAME, 20000, 2000);
        // VIP-подписка.
        putPayVip(new String[] { "vip7", "subscription_vip_7", "subscription_vip_7_auto_off" }, PAY_DAYS_VIP7);
        putPayVip(new String[] { "vip30", "subscription_vip_30", "subscription_vip_30_auto_off" }, PAY_DAYS_VIP30);
        // Переименование и стикеры.
        putPaySimple(new String[] { "rename" }, PAY_KIND_RENAME);
        putPaySimple(new String[] { "stickers_1", "stickers_2" }, PAY_KIND_STICKER);
    }

    private static void putPayCurrency(String[] ids, int moneyType, int count, int bonus) {
        for (String id : ids) {
            PayProduct p = new PayProduct();
            p.kind = PAY_KIND_CURRENCY;
            p.moneyType = moneyType;
            p.count = count;
            p.bonus = bonus;
            PAY_PRODUCTS.put(id, p);
        }
    }

    private static void putPayDeposit(String[] ids, int moneyType, int count, int bonus) {
        for (String id : ids) {
            PayProduct p = new PayProduct();
            p.kind = PAY_KIND_DEPOSIT;
            p.moneyType = moneyType;
            p.count = count;
            p.bonus = bonus;
            PAY_PRODUCTS.put(id, p);
        }
    }

    private static void putPayVip(String[] ids, int days) {
        for (String id : ids) {
            PayProduct p = new PayProduct();
            p.kind = PAY_KIND_VIP;
            p.days = days;
            PAY_PRODUCTS.put(id, p);
        }
    }

    private static void putPaySimple(String[] ids, int kind) {
        for (String id : ids) {
            PayProduct p = new PayProduct();
            p.kind = kind;
            PAY_PRODUCTS.put(id, p);
        }
    }

    private static DepositData copyDeposit(DepositData src) {
        if (src == null) {
            return null;
        }
        DepositData d = new DepositData();
        d.moneyType = src.moneyType;
        d.dividendsByDays = src.dividendsByDays == null ? new int[5] : src.dividendsByDays.clone();
        if (d.dividendsByDays.length < 5) {
            int[] n = new int[5];
            System.arraycopy(d.dividendsByDays, 0, n, 0, d.dividendsByDays.length);
            d.dividendsByDays = n;
        }
        d.startDate = src.startDate;
        d.progress = src.progress;
        d.todayDividend = src.todayDividend;
        d.lastCollectDay = src.lastCollectDay;
        return d;
    }

    private static ArrayList<DepositData> copyDeposits(ArrayList<DepositData> src) {
        ArrayList<DepositData> res = new ArrayList<DepositData>();
        if (src != null) {
            for (DepositData d : src) {
                if (d != null) {
                    res.add(copyDeposit(d));
                }
            }
        }
        return res;
    }

    private static int nowSeconds() {
        return (int) (System.currentTimeMillis() / 1000L);
    }

    private static long todayEpochDay() {
        return java.time.LocalDate.now().toEpochDay();
    }

    private static int activeVipExpiry(int expiry) {
        return expiry > nowSeconds() ? expiry : 0;
    }

    /** Пересчитывает todayDividend у вкладов по текущему дню (выплата раз в сутки). */
    private static void refreshDeposits() {
        long today = todayEpochDay();
        for (int i = pDeposits.size() - 1; i >= 0; i--) {
            DepositData d = pDeposits.get(i);
            if (d == null) {
                pDeposits.remove(i);
                continue;
            }
            if (d.progress >= 0 && d.progress < 5 && today > d.lastCollectDay) {
                d.todayDividend = d.dividendsByDays[d.progress];
            } else {
                d.todayDividend = 0;
            }
            if (d.progress >= 5) {
                pDeposits.remove(i);
            }
        }
    }

    private static String formatDeposits() {
        StringBuilder sb = new StringBuilder();
        for (DepositData d : pDeposits) {
            if (d == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(d.moneyType).append(',')
                    .append(d.startDate).append(',')
                    .append(d.progress).append(',')
                    .append(d.lastCollectDay);
            for (int i = 0; i < 5; i++) {
                sb.append(',').append(d.dividendsByDays[i]);
            }
        }
        return sb.toString();
    }

    private static void parseDepositsInto(String csv, ArrayList<DepositData> out) {
        out.clear();
        if (csv == null || csv.trim().length() == 0) {
            return;
        }
        String[] parts = csv.split(";");
        for (String part : parts) {
            String s = part.trim();
            if (s.length() == 0) {
                continue;
            }
            String[] f = s.split(",");
            if (f.length < 9) {
                continue;
            }
            try {
                DepositData d = new DepositData();
                d.moneyType = Integer.parseInt(f[0].trim());
                d.startDate = Integer.parseInt(f[1].trim());
                d.progress = Integer.parseInt(f[2].trim());
                d.lastCollectDay = Long.parseLong(f[3].trim());
                for (int i = 0; i < 5; i++) {
                    d.dividendsByDays[i] = Integer.parseInt(f[4 + i].trim());
                }
                d.todayDividend = 0;
                out.add(d);
            } catch (Exception ignored) {
            }
        }
    }

    private static void writeDepositStructure(DataOutputStream out, DepositData d) throws IOException {
        out.writeShort((short) d.moneyType);
        out.writeShort(d.dividendsByDays.length);
        for (int i = 0; i < d.dividendsByDays.length; i++) {
            out.writeInt(d.dividendsByDays[i]);
        }
        out.writeInt(d.startDate);
        out.writeInt(d.progress);
        out.writeInt(d.todayDividend);
    }

    /** Список id оружия, выдаваемого как «арендованное» на время VIP. */
    private static int[] vipWeaponIds() {
        ArrayList<Integer> ids = new ArrayList<Integer>();
        for (GameCatalog.Item it : GameCatalog.items.values()) {
            if (it != null && "weapon".equals(it.kind) && it.id > 0) {
                ids.add(Integer.valueOf(it.id));
            }
        }
        int[] res = new int[ids.size()];
        for (int i = 0; i < res.length; i++) {
            res[i] = ids.get(i).intValue();
        }
        return res;
    }

    private static void writeRentedItemsStructureData(DataOutputStream out, int vipExpiry) throws IOException {
        int until = activeVipExpiry(vipExpiry);
        out.writeInt(until);
        if (until > 0) {
            int[] ids = vipWeaponIds();
            out.writeShort(ids.length);
            for (int i = 0; i < ids.length; i++) {
                out.writeShort((short) ids[i]);
            }
        } else {
            out.writeShort(0);
        }
    }

    private static int teamHatId(TeamMember tm, GameCatalog.Merc merc) {
        if (tm != null && tm.hatId != 0) {
            return tm.hatId;
        }
        return merc != null ? merc.hatId : 0;
    }

    private static int teamArtifactId(TeamMember tm, GameCatalog.Merc merc) {
        if (tm != null && tm.artifactId != 0) {
            return tm.artifactId;
        }
        return merc != null ? merc.artifactId : 0;
    }

    private static void bindProfile(ProfileData d) {
        if (d == null) {
            return;
        }
        if (gBound == d) {
            return;
        }
        if (gBound != null) {
            copyWorkingTo(gBound);
        }
        copyProfileToWorking(d);
        profilePath = d.profileFile;
        gBound = d;
    }

    private static void unbindProfile() {
        if (gBound != null) {
            copyWorkingTo(gBound);
            gBound = null;
        }
    }

    private static File profilesDir() {
        File pf = new File(gPrimaryProfilePath);
        File parent = pf.getAbsoluteFile().getParentFile();
        return new File(parent, "profiles");
    }

    private static void initProfilesOnStartup() {
        gPrimaryProfilePath = profilePath;
        gProfiles.clear();
        gLoginToProfile.clear();
        gIpToProfile.clear();
        gBound = null;
        resetWorkingDefaults();
        loadProfile();
        ProfileData prim = new ProfileData();
        prim.primary = true;
        prim.profileFile = gPrimaryProfilePath;
        copyWorkingTo(prim);
        gPrimary = prim;
        gProfiles.add(prim);
        if (prim.loginId != null && prim.loginId.length() > 0) {
            gLoginToProfile.put(prim.loginId, prim);
        }
        File dir = profilesDir();
        File[] files = dir.isDirectory() ? dir.listFiles() : null;
        if (files != null) {
            Arrays.sort(files, new java.util.Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            for (File f : files) {
                if (!f.isFile() || !f.getName().endsWith(".properties")) {
                    continue;
                }
                resetWorkingDefaults();
                profilePath = f.getPath();
                loadProfile();
                ProfileData d = new ProfileData();
                d.profileFile = f.getPath();
                copyWorkingTo(d);
                if (d.id == prim.id) {
                    continue;
                }
                gProfiles.add(d);
                if (d.loginId != null && d.loginId.length() > 0) {
                    gLoginToProfile.put(d.loginId, d);
                }
                log("Secondary profile loaded: id=" + d.id + " loginId=" + d.loginId + " name=" + d.name + " file=" + d.profileFile);
            }
        }
        copyProfileToWorking(gPrimary);
        profilePath = gPrimaryProfilePath;
        gBound = gPrimary;
    }

    private static ProfileData createSecondaryProfile(String loginId) {
        if (gBound != null) {
            copyWorkingTo(gBound);
            gBound = null;
        }
        int nextId = PROFILE_ID + 1;
        for (ProfileData d : gProfiles) {
            if (d.id >= nextId) {
                nextId = d.id + 1;
            }
        }
        int num = nextId - PROFILE_ID + 1; // 10002 -> 2
        File dir = profilesDir();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String file = new File(dir, nextId + ".properties").getPath();
        resetWorkingDefaults();
        pId = nextId;
        pName = "Player" + num;
        pLoginId = loginId;
        pSessionKey = String.format(Locale.US, "offline-session-%04d", num);
        applyLanTestOverrides();
        profilePath = file;
        ProfileData d = new ProfileData();
        d.profileFile = file;
        copyWorkingTo(d);
        saveProfile();
        copyWorkingTo(d);
        log("Created secondary profile: id=" + d.id + " name=" + d.name + " loginId=" + d.loginId + " file=" + file);
        return d;
    }

    private static ProfileData resolveLoginProfile(String loginId, String ip) {
        String key = loginId == null ? "" : loginId.trim();
        if (key.length() == 0 || "local".equalsIgnoreCase(key) || "user".equalsIgnoreCase(key)) {
            bindProfile(gPrimary);
            gIpToProfile.put(ip, gPrimary);
            return gPrimary;
        }
        if (gPrimary.loginId == null || gPrimary.loginId.length() == 0) {
            // Первое реальное устройство занимает основной профиль (сохранение прогресса).
            bindProfile(gPrimary);
            pLoginId = key;
            saveProfile();
            gLoginToProfile.put(key, gPrimary);
            gIpToProfile.put(ip, gPrimary);
            log("Primary profile bound to loginId=" + key);
            return gPrimary;
        }
        if (key.equals(gPrimary.loginId)) {
            bindProfile(gPrimary);
            gIpToProfile.put(ip, gPrimary);
            return gPrimary;
        }
        ProfileData d = gLoginToProfile.get(key);
        if (d == null) {
            d = createSecondaryProfile(key);
            gProfiles.add(d);
            gLoginToProfile.put(key, d);
        }
        bindProfile(d);
        gIpToProfile.put(ip, d);
        return d;
    }

    private static boolean containsUtf(byte[] payload, String s) {
        if (payload == null || s == null || s.length() == 0) {
            return false;
        }
        byte[] str = s.getBytes(StandardCharsets.UTF_8);
        if (str.length + 2 > payload.length || str.length > 65535) {
            return false;
        }
        int first = (str.length >> 8) & 0xFF;
        int second = str.length & 0xFF;
        for (int i = 0; i + 2 + str.length <= payload.length; i++) {
            if ((payload[i] & 0xFF) != first || (payload[i + 1] & 0xFF) != second) {
                continue;
            }
            boolean ok = true;
            for (int j = 0; j < str.length; j++) {
                if (payload[i + 2 + j] != str[j]) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return true;
            }
        }
        return false;
    }

    private static ProfileData findProfileForFrame(Frame f, String ip, boolean achieve) {
        ProfileData d = null;
        for (ProfileData p : gProfiles) {
            if (p.sessionKey != null && p.sessionKey.length() > 0 && containsUtf(f.payload, p.sessionKey)) {
                d = p;
                break;
            }
        }
        if (d == null) {
            for (ProfileData p : gProfiles) {
                if (p.loginId != null && p.loginId.length() >= 6 && containsUtf(f.payload, p.loginId)) {
                    d = p;
                    break;
                }
            }
        }
        if (d != null) {
            if (ip != null) {
                gIpToProfile.put(ip, d);
            }
            return d;
        }
        // Ping от устройства с тем же IP (например, эмулятор на ПК): если какому-то профилю
        // готовится push (CallToBattle), отдаём Ping ему, чтобы приглашение дошло.
        if (f.id == 16 || f.id == 3002 || f.id == 3003) {
            for (ProfileData p : gProfiles) {
                if (!p.pendingFrames.isEmpty()) {
                    return p;
                }
            }
        }
        if (ip != null) {
            d = gIpToProfile.get(ip);
        }
        return d != null ? d : gPrimary;
    }

    private OfflineServer() {
    }

    /** Сброс флагов остановки перед повторным запуском сервера в том же процессе (Android-сервис). */
    public static void resetForStart() {
        synchronized (STATE_LOCK) {
            gShuttingDown = false;
            gShutdownDone = false;
        }
    }

    public static void main(String[] args) throws Exception {
        String host = "0.0.0.0";
        int port = 18080;
        String logPath = null;
        for (int i = 0; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) {
                host = args[++i];
            } else if ("--port".equals(args[i]) && i + 1 < args.length) {
                port = Integer.parseInt(args[++i]);
            } else if ("--log".equals(args[i]) && i + 1 < args.length) {
                logPath = args[++i];
            } else if ("--profile".equals(args[i]) && i + 1 < args.length) {
                profilePath = args[++i];
            } else if ("--heroic-day".equals(args[i]) && i + 1 < args.length) {
                heroicDayOverride = Long.parseLong(args[++i]);
            } else if ("--lan-test".equals(args[i])) {
                lanTestMode = true;
            } else if ("--help".equals(args[i]) || "-h".equals(args[i])) {
                System.out.println("Usage: java com.wormix.offline.OfflineServer [--host 0.0.0.0] [--port 18080] [--log server.log] [--profile profile.properties] [--lan-test]");
                return;
            }
        }
        synchronized (STATE_LOCK) {
            if (gShuttingDown) {
                return;
            }
            if (logPath != null) {
                logWriter = new PrintWriter(new FileOutputStream(logPath, true), true);
            }
        }
        GameCatalog.load();
        log("Game data loaded: items=" + GameCatalog.items.size()
                + ", reagents=" + GameCatalog.reagentPrices.size()
                + ", recipes=" + GameCatalog.recipes.size()
                + ", families=" + GameCatalog.families.size()
                + ", achievements=" + GameCatalog.achievements.size()
                + ", bools=" + GameCatalog.boolPoints.size()
                + ", awards=" + GameCatalog.awards.size());
        initProfilesOnStartup();
        if (gShuttingDown) {
            log("Wormix OfflineServer start aborted: shutdown requested");
            return;
        }
        log("Profile file: " + profilePath + " (soloMissionId=" + pCurSoloMissionId + ", level=" + pLevel + ", exp=" + pExperience + ", money=" + pMoney + ", realMoney=" + pRealMoney + ", rating=" + pRating + ")");
        ServerSocket serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(InetAddress.getByName(host), port));
        gHttpServerSocket = serverSocket;
        log("Wormix OfflineServer listening on " + host + ":" + port);
        log("MD5 runtime key = " + MD5_KEY);
        // PvP/co-op: отдельные порты (60502 — как в оригинальном конфиге, 5190 — policy-сервер Flash)
        // + demux на основном порту, если в патченном SWF порт PvP совпадает с HTTP (18080).
        startPolicyServer(5190);
        startPvpListener(60502);
        while (!gShuttingDown) {
            final Socket socket;
            try {
                socket = serverSocket.accept();
            } catch (IOException e) {
                if (gShuttingDown) {
                    break;
                }
                throw e;
            }
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    handleClient(socket);
                }
            }, "wormix-client");
            t.setDaemon(true);
            t.start();
        }
        log("Wormix OfflineServer stopped");
        closeServerSocket(serverSocket);
        if (gHttpServerSocket == serverSocket) {
            gHttpServerSocket = null;
        }
    }

    /**
     * Корректная остановка сервера: сохраняет текущий профиль на диск (tmp -> fsync -> rename)
     * и закрывает слушающие сокеты/активные PvP-соединения. Вызывается из Android-сервиса при выходе из игры.
     * Повторный вызов безопасен; после остановки main() можно запустить снова в том же процессе.
     */
    public static void shutdownAndSave() {
        synchronized (STATE_LOCK) {
            if (gShutdownDone) {
                return;
            }
            gShutdownDone = true;
            gShuttingDown = true;
            try {
                if (gPrimary != null) {
                    // bindProfile сохранит текущее рабочее состояние в прежний gBound (если он был),
                    // затем загрузит основной профиль; saveProfile запишет его на диск.
                    bindProfile(gPrimary);
                    saveProfile();
                    copyWorkingTo(gPrimary);
                } else if (gBound != null) {
                    saveProfile();
                    copyWorkingTo(gBound);
                }
                log("Shutdown: profile saved");
            } catch (Throwable t) {
                log("Shutdown save error: " + t);
            }
            try {
                for (PvpBattle b : new ArrayList<PvpBattle>(gPvpBattles.values())) {
                    for (PvpConn c : b.conns) {
                        if (c != null) {
                            c.closeQuietly();
                        }
                    }
                }
                gPvpBattles.clear();
                gPvpPartnerQueue.clear();
                gPvpWagerQueue.clear();
            } catch (Throwable ignored) {
            }
            closeServerSocket(gHttpServerSocket);
            gHttpServerSocket = null;
            closeServerSocket(gPvpServerSocket);
            gPvpServerSocket = null;
            closeServerSocket(gPolicyServerSocket);
            gPolicyServerSocket = null;
            try {
                PrintWriter w = logWriter;
                logWriter = null;
                if (w != null) {
                    w.flush();
                    w.close();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void closeServerSocket(ServerSocket ss) {
        if (ss != null) {
            try {
                ss.close();
            } catch (IOException ignored) {
            }
        }
    }

    // ------------------------------------------------------------------
    // HTTP
    // ------------------------------------------------------------------

    private static void handleClient(Socket socket) {
        String peer = String.valueOf(socket.getRemoteSocketAddress());
        try {
            socket.setSoTimeout(15000);
            BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
            in.mark(1);
            int firstByte = in.read();
            if (firstByte < 0) {
                socket.close();
                return;
            }
            in.reset();
            // Demux: HTTP-запросы начинаются с методов (POST/GET/HEAD...), PvP-фрейм — с flags (0xFF и т.п.).
            boolean looksHttp = firstByte >= 'A' && firstByte <= 'Z';
            if (!looksHttp) {
                handlePvpSocket(socket, in, peer);
                return;
            }
            String requestLine = readHttpLine(in);
            if (requestLine == null || requestLine.length() == 0) {
                socket.close();
                return;
            }
            String[] parts = requestLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "";
            String target = parts.length > 1 ? parts[1] : "/";
            Map<String, String> headers = new HashMap<String, String>();
            String line;
            while ((line = readHttpLine(in)) != null && line.length() > 0) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(line.substring(0, colon).trim().toLowerCase(Locale.US), line.substring(colon + 1).trim());
                }
            }
            int contentLength = 0;
            String cl = headers.get("content-length");
            if (cl != null) {
                try {
                    contentLength = Integer.parseInt(cl.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            byte[] body = new byte[contentLength];
            int read = 0;
            while (read < contentLength) {
                int n = in.read(body, read, contentLength - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }

            if (!"POST".equalsIgnoreCase(method)) {
                String text = "Wormix OfflineServer OK\n";
                byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                sendHttp(socket.getOutputStream(), "text/plain; charset=utf-8", bytes);
                log(peer + " " + method + " " + target + " -> 200 text");
                return;
            }

            boolean achieve = target.contains("wormix_achieve_android_2.3.0");
            String route = achieve ? "achieve" : "main";
            log(peer + " POST " + target + " [" + route + "] body=" + read + " bytes");
            String remoteIp = socket.getInetAddress() != null ? socket.getInetAddress().getHostAddress() : "";
            byte[] responseBody = processBody(body, read, achieve, remoteIp);
            sendHttp(socket.getOutputStream(), "application/octet-stream", responseBody);
            log(peer + " -> response " + responseBody.length + " bytes");
        } catch (IOException e) {
            log(peer + " IO error: " + e);
        } catch (RuntimeException e) {
            log(peer + " server error: " + e);
            e.printStackTrace(System.out);
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String readHttpLine(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int c;
        boolean any = false;
        while ((c = in.read()) >= 0) {
            any = true;
            if (c == '\n') {
                break;
            }
            if (c != '\r') {
                baos.write(c);
            }
        }
        if (!any) {
            return null;
        }
        return new String(baos.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static void sendHttp(OutputStream out, String contentType, byte[] body) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 200 OK\r\n");
        sb.append("Content-Type: ").append(contentType).append("\r\n");
        sb.append("Content-Length: ").append(body.length).append("\r\n");
        sb.append("Cache-Control: no-store\r\n");
        sb.append("Connection: close\r\n");
        sb.append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    // ------------------------------------------------------------------
    // Framing
    // ------------------------------------------------------------------

    private static final class Frame {
        int id;
        byte[] payload;
    }

    private static List<Frame> parseFrames(byte[] data, int length) {
        List<Frame> frames = new ArrayList<Frame>();
        int off = 0;
        while (off + 7 <= length) {
            int flags = data[off] & 0xFF;
            int cmdField = ((data[off + 1] & 0xFF) << 8) | (data[off + 2] & 0xFF);
            long lenField = ((long) (data[off + 3] & 0xFF) << 24)
                    | ((long) (data[off + 4] & 0xFF) << 16)
                    | ((long) (data[off + 5] & 0xFF) << 8)
                    | (long) (data[off + 6] & 0xFF);
            int id = cmdField & 0x7FFF;
            int payloadLen = (int) (lenField & 0x3FFFFFFFL);
            off += 7;
            if (payloadLen < 0 || off + payloadLen > length) {
                log("  bad frame: flags=0x" + Integer.toHexString(flags) + " id=" + id
                        + " declaredLen=" + payloadLen + " remaining=" + (length - off));
                break;
            }
            byte[] payload = new byte[payloadLen];
            System.arraycopy(data, off, payload, 0, payloadLen);
            off += payloadLen;
            Frame f = new Frame();
            f.id = id;
            f.payload = payload;
            frames.add(f);
        }
        return frames;
    }

    private static byte[] buildFrame(int id, byte[] payload, boolean appendMd5) {
        try {
            byte[] data = payload == null ? new byte[0] : payload;
            if (appendMd5) {
                data = appendMd5(data);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream(data.length + 7);
            DataOutputStream out = new DataOutputStream(baos);
            out.writeByte(0xFF);
            out.writeShort(id);
            out.writeInt(data.length);
            out.write(data);
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] appendMd5(byte[] payload) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            md.update(payload);
            md.update(MD5_KEY.getBytes(StandardCharsets.UTF_8));
            byte[] digest = md.digest();
            byte[] result = new byte[payload.length + digest.length];
            System.arraycopy(payload, 0, result, 0, payload.length);
            System.arraycopy(digest, 0, result, payload.length, digest.length);
            return result;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String cmdName(int id) {
        String n = CMD_NAMES.get(id);
        return n != null ? n : ("CMD_" + id);
    }

    // ------------------------------------------------------------------
    // Dispatch
    // ------------------------------------------------------------------

    private static String parseLoginIdForRouting(byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            return in.readUTF();
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] processBody(byte[] body, int length, boolean achieve, String remoteIp) {
        List<Frame> frames = parseFrames(body, length);
        ByteArrayOutputStream responses = new ByteArrayOutputStream();
        synchronized (STATE_LOCK) {
            if (gShuttingDown) {
                return responses.toByteArray();
            }
            try {
                ProfileData bodyProfile = null;
                for (Frame f : frames) {
                    log("  <- [" + (achieve ? "achieve" : "main") + "] id=" + f.id + " (" + cmdName(f.id)
                            + ") payload=" + f.payload.length + " bytes " + hexPreview(f.payload, 24)
                            + (bodyProfile != null ? " [profile " + bodyProfile.id + "]" : ""));
                    byte[] response;
                    if (!achieve && f.id == 20) {
                        parseLoginRequest(f.payload);
                        String loginId = parseLoginIdForRouting(f.payload);
                        ProfileData d = resolveLoginProfile(loginId, remoteIp);
                        d.lastSeen = System.currentTimeMillis();
                        bodyProfile = d;
                        bindProfile(d);
                        applyDailyRatingAwards();
                        response = buildFrame(10001, buildEnterAccountPayload(), true);
                        log("     Login routed: loginId=" + loginId + " -> profile id=" + d.id + " name=" + pName);
                    } else {
                        ProfileData d = findProfileForFrame(f, remoteIp, achieve);
                        if (d == null) {
                            d = gPrimary;
                        }
                        d.lastSeen = System.currentTimeMillis();
                        if (bodyProfile == null) {
                            bodyProfile = d;
                        }
                        bindProfile(d);
                        response = achieve ? handleAchieve(f) : handleMain(f);
                    }
                    if (response != null) {
                        try {
                            responses.write(response);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                        log("  -> response frame " + (response.length >= 7 ? String.valueOf((((response[1] & 0xFF) << 8) | (response[2] & 0xFF)) & 0x7FFF) : "?")
                                + " (" + response.length + " bytes)");
                    }
                }
                // Отложенные push-сообщения (например, CallToBattle другу по main HTTP).
                if (!achieve && bodyProfile != null) {
                    bindProfile(bodyProfile);
                    while (!bodyProfile.pendingFrames.isEmpty()) {
                        byte[] pf = bodyProfile.pendingFrames.poll();
                        try {
                            responses.write(pf);
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                        log("  -> pushed frame id=" + (pf.length >= 3 ? String.valueOf((((pf[1] & 0xFF) << 8) | (pf[2] & 0xFF)) & 0x7FFF) : "?")
                                + " (" + pf.length + " bytes) -> profile " + bodyProfile.id);
                    }
                }
            } finally {
                unbindProfile();
            }
        }
        return responses.toByteArray();
    }

    private static byte[] handleMain(Frame f) {
        try {
            switch (f.id) {
                case 20: // LoginByProfileStringId (обрабатывается в processBody до привязки профиля)
                    parseLoginRequest(f.payload);
                    synchronized (STATE_LOCK) {
                        return buildFrame(10001, buildEnterAccountPayload(), true);
                    }
                case 18: // GetFriendListPage -> GetFriendListPageResult (список друзей/напарников для меню выбора)
                    return buildFrame(10018, buildFriendListPageResultPayload(), false);
                case 6: // client.StartBattle
                    return buildFrame(10006, buildStartBattleResultPayload(f.payload), true);
                case 84: // EndBattle
                    return buildFrame(10121, buildEndBattleResultPayload(f.payload), false);
                case 3: // BuyShopItems
                    return handleBuyShopItems(f.payload);
                case 86: // UpgradeWeapon
                    return handleUpgradeWeapon(f.payload);
                case 88: // DowngradeWeapon
                    return handleDowngradeWeapon(f.payload);
                case 99: // AssembleEquip
                    return handleAssembleEquip(f.payload);
                case 93: // GetFriendsForBoss
                    return handleGetFriendsForBoss(f.payload);
                case 14: // DistributePoints
                    return handleDistributePoints(f.payload);
                case 15: // ResetParameters
                    return handleResetParameters(f.payload);
                case 12: // AddToGroup (наём бота/друга в команду)
                    return handleAddToGroup(f.payload);
                case 13: // RemoveFromGroup
                    return handleRemoveFromGroup(f.payload);
                case 22: // ReorderGroup
                    return handleReorderGroup(f.payload);
                case 25: // SelectStuff
                    return handleSelectStuff(f.payload);
                case 36: // BuyRace (покупка расы за фузы/рубины)
                    return handleBuyRace(f.payload);
                case 49: // BuyReactionRate
                    return handleBuyReactionRate(f.payload);
                case 104: // SetName
                    return handleSetName(f.payload);
                case 57: // SyncInvestedAwardPoints
                    return handleSyncInvestedAwardPoints(f.payload);
                case 103: // GoogleValidateInappPurchase (бесплатные донат-покупки)
                    return handleGoogleValidateInappPurchase(f.payload);
                case 133: // GetDividend (сбор ежедневных выплат по вкладам)
                    return handleGetDividend();
                case 708: // GetArena
                    synchronized (STATE_LOCK) {
                        return buildFrame(10004, buildArenaResultPayload(), false);
                    }
                case 19: // GetRating
                    synchronized (STATE_LOCK) {
                        applyDailyRatingAwards();
                        return buildFrame(10019, buildGetRatingResultPayload(f.payload), false);
                    }
                case 5: // GetProfiles
                    return buildFrame(10005, new byte[] { 0, 0 }, false);
                case 16: // Ping
                    return buildFrame(10017, new byte[0], false);
                case 87: // CheatDetected
                    parseCheatDetected(f.payload);
                    return null;
                case 138: // CrashLog
                    parseCrashLog(f.payload);
                    return null;
                case 134: // DesyncLog
                case 60:  // Disconnect
                case 202: // SetLocale
                case 200: // RegisterForNotify
                case 201: // NotifyProfile
                    return null;
                default:
                    log("     no handler for main id=" + f.id + " (" + cmdName(f.id) + "), replying 200 with empty body");
                    return null;
            }
        } catch (Exception e) {
            log("  error handling main id=" + f.id + ": " + e);
            e.printStackTrace(System.out);
            return null;
        }
    }

    private static byte[] handleAchieve(Frame f) {
        try {
            switch (f.id) {
                case 3001: { // AchieveLogin
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(baos);
                    out.writeUTF(ACHIEVE_SESSION);
                    out.writeInt((int) (System.currentTimeMillis() / 1000L));
                    out.flush();
                    return buildFrame(13001, baos.toByteArray(), true);
                }
                case 3002: { // GetAchievements
                    DataInputStream in = new DataInputStream(new ByteArrayInputStream(f.payload));
                    String profileId = safeReadUTF(in, "offline");
                    int investedReq = 0;
                    try {
                        investedReq = in.readByte();
                    } catch (EOFException ignored) {
                    }
                    List<Integer> idx = new ArrayList<Integer>();
                    List<Integer> vals = new ArrayList<Integer>();
                    List<Integer> bools = new ArrayList<Integer>();
                    synchronized (STATE_LOCK) {
                        for (Map.Entry<Integer, Integer> e : pAchValues.entrySet()) {
                            if (e.getValue() != null && e.getValue().intValue() != 0) {
                                idx.add(e.getKey());
                                vals.add(e.getValue());
                            }
                        }
                        bools.addAll(pAchBools);
                        log("     GetAchievements: profileId=" + profileId + " clientInvested=" + investedReq
                                + " -> values=" + idx.size() + " bools=" + bools.size()
                                + " invested=" + pInvestedAwardPoints
                                + " earnedPoints=" + GameCatalog.earnedAwardPoints(pAchValues, pAchBools));
                    }
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(baos);
                    out.writeUTF(profileId);
                    writeIntArray(out, idx);
                    writeIntArray(out, vals);
                    writeIntArray(out, bools);
                    out.writeByte(pInvestedAwardPoints & 0xFF);
                    out.flush();
                    return buildFrame(13003, baos.toByteArray(), true);
                }
                case 3003: { // IncreaseAchievements
                    DataInputStream in = new DataInputStream(new ByteArrayInputStream(f.payload));
                    String sessionId = in.readUTF();
                    int[] ids = readIntArray(in);
                    int[] rises = readIntArray(in);
                    int[] inBools = readIntArray(in);
                    int timeScale = in.readInt();
                    LinkedHashMap<Integer, Integer> agg = new LinkedHashMap<Integer, Integer>();
                    for (int i = 0; i < ids.length; i++) {
                        int delta = i < rises.length ? rises[i] : 0;
                        if (delta == 0) {
                            continue;
                        }
                        Integer key = Integer.valueOf(ids[i]);
                        Integer prev = agg.get(key);
                        agg.put(key, Integer.valueOf((prev == null ? 0 : prev.intValue()) + delta));
                    }
                    List<Integer> outIds = new ArrayList<Integer>();
                    List<Integer> outVals = new ArrayList<Integer>();
                    List<Integer> thIds = new ArrayList<Integer>();
                    List<Integer> thOld = new ArrayList<Integer>();
                    List<Integer> outBools = new ArrayList<Integer>();
                    synchronized (STATE_LOCK) {
                        for (Map.Entry<Integer, Integer> e : agg.entrySet()) {
                            int id = e.getKey().intValue();
                            int delta = e.getValue().intValue();
                            int oldV = pAchValues.containsKey(e.getKey()) ? pAchValues.get(e.getKey()).intValue() : 0;
                            int newV = Math.max(0, oldV + delta);
                            pAchValues.put(e.getKey(), Integer.valueOf(newV));
                            outIds.add(e.getKey());
                            outVals.add(Integer.valueOf(newV));
                            GameCatalog.Ach a = GameCatalog.achievements.get(e.getKey());
                            if (a != null) {
                                boolean crossed = false;
                                for (int t : a.thresholds) {
                                    if (oldV < t && newV >= t) {
                                        crossed = true;
                                        break;
                                    }
                                }
                                if (crossed) {
                                    thIds.add(e.getKey());
                                    thOld.add(Integer.valueOf(oldV));
                                }
                            }
                        }
                        for (int i = 0; i < inBools.length; i++) {
                            int bid = inBools[i];
                            if (bid >= 0 && bid < GameCatalog.boolMax && pAchBools.add(Integer.valueOf(bid))) {
                                outBools.add(Integer.valueOf(bid));
                            }
                        }
                        // Автодополнение total-достижений боссов, когда собраны все под-достижения.
                        for (GameCatalog.BoolGroup g : GameCatalog.boolGroups) {
                            if (g.totalId < 0 || g.achIds.length == 0) {
                                continue;
                            }
                            if (pAchBools.contains(Integer.valueOf(g.totalId))) {
                                continue;
                            }
                            boolean all = true;
                            for (int aid : g.achIds) {
                                if (!pAchBools.contains(Integer.valueOf(aid))) {
                                    all = false;
                                    break;
                                }
                            }
                            if (all) {
                                pAchBools.add(Integer.valueOf(g.totalId));
                                outBools.add(Integer.valueOf(g.totalId));
                            }
                        }
                        saveProfile();
                        log("     IncreaseAchievements: session=" + sessionId + " inIds=" + ids.length
                                + " inRises=" + rises.length + " inBools=" + inBools.length + " timeScale=" + (timeScale & 0xFFFFFFFFL)
                                + " -> ids=" + outIds + " vals=" + outVals
                                + " thresholdIds=" + thIds + " thresholdOld=" + thOld
                                + " bools=" + outBools
                                + " earnedPoints=" + GameCatalog.earnedAwardPoints(pAchValues, pAchBools));
                    }
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(baos);
                    writeIntArray(out, outIds);
                    writeIntArray(out, outVals);
                    writeIntArray(out, thIds);
                    writeIntArray(out, thOld);
                    writeIntArray(out, outBools);
                    out.writeInt(timeScale); // timeSequence должен совпадать с timeScale запроса
                    out.writeByte(pInvestedAwardPoints & 0xFF);
                    out.flush();
                    // клиентский deser вызывает isSecure, поэтому MD5 добавляем несмотря на serialize-заглушку
                    return buildFrame(13004, baos.toByteArray(), true);
                }
                case 3005: { // ChooseBonusItem
                    int itemId = 0;
                    if (f.payload.length >= 4) {
                        itemId = new DataInputStream(new ByteArrayInputStream(f.payload)).readInt();
                    }
                    int result = SHOP_MIN_REQUIREMENTS;
                    synchronized (STATE_LOCK) {
                        GameCatalog.Award aw = GameCatalog.awardsById.get(Integer.valueOf(itemId));
                        if (aw != null) {
                            boolean owned = isItemOwned(itemId);
                            int earned = GameCatalog.earnedAwardPoints(pAchValues, pAchBools);
                            int available = earned / AWARD_POINTS_PER_ITEM - pInvestedAwardPoints;
                            if (owned) {
                                result = SHOP_MIN_REQUIREMENTS;
                            } else if (available <= 0) {
                                result = SHOP_NOT_ENOUGH_MONEY;
                            } else if (aw.level > pInvestedAwardPoints + 1) {
                                result = SHOP_MIN_REQUIREMENTS;
                            } else {
                                giveItem(itemId);
                                pInvestedAwardPoints++;
                                result = SHOP_SUCCESS;
                                saveProfile();
                            }
                            log("     ChooseBonusItem: itemId=" + itemId + " level=" + aw.level + " owned=" + owned
                                    + " earned=" + earned + " available=" + available
                                    + " invested=" + pInvestedAwardPoints + " -> result=" + result);
                        } else {
                            log("     ChooseBonusItem: itemId=" + itemId + " is not an award item -> result=" + result);
                        }
                    }
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(baos);
                    out.writeShort(result);
                    out.writeInt(itemId);
                    out.flush();
                    return buildFrame(13006, baos.toByteArray(), true);
                }
                case 3010: { // BuyResetBonusItems
                    int requestNum = 0;
                    if (f.payload.length >= 4) {
                        requestNum = new DataInputStream(new ByteArrayInputStream(f.payload)).readInt();
                    }
                    int result = SHOP_ERROR;
                    synchronized (STATE_LOCK) {
                        if (pRealMoney < RESET_AWARDS_REAL_MONEY_COST) {
                            result = SHOP_NOT_ENOUGH_MONEY;
                        } else if (pInvestedAwardPoints <= 0) {
                            result = SHOP_MIN_REQUIREMENTS;
                        } else {
                            pRealMoney -= RESET_AWARDS_REAL_MONEY_COST;
                            for (GameCatalog.Award aw : GameCatalog.awards) {
                                int id = aw.itemId;
                                if (GameCatalog.kindOf(id) == 0) {
                                    pWeapons.remove(Integer.valueOf(id));
                                } else {
                                    pStuff.remove(Integer.valueOf(id));
                                    if (pHatId == id) {
                                        pHatId = 0;
                                    }
                                    if (pArtifactId == id) {
                                        pArtifactId = 0;
                                    }
                                    for (TeamMember tm : pTeam) {
                                        if (tm.hatId == id) {
                                            tm.hatId = 0;
                                        }
                                        if (tm.artifactId == id) {
                                            tm.artifactId = 0;
                                        }
                                    }
                                }
                            }
                            pInvestedAwardPoints = 0;
                            result = SHOP_SUCCESS;
                            saveProfile();
                        }
                        log("     BuyResetBonusItems: requestNum=" + requestNum + " -> result=" + result
                                + " realMoney=" + pRealMoney + " invested=" + pInvestedAwardPoints);
                    }
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    DataOutputStream out = new DataOutputStream(baos);
                    out.writeShort(result);
                    out.writeInt(requestNum);
                    out.flush();
                    return buildFrame(13010, baos.toByteArray(), true);
                }
                case 16: // Ping
                    return buildFrame(10017, new byte[0], false);
                default:
                    log("     no handler for achieve id=" + f.id + ", replying 200 with empty body");
                    return null;
            }
        } catch (Exception e) {
            log("  error handling achieve id=" + f.id + ": " + e);
            e.printStackTrace(System.out);
            return null;
        }
    }

    private static boolean isItemOwned(int itemId) {
        int kind = GameCatalog.kindOf(itemId);
        if (kind == 0) {
            Integer c = pWeapons.get(Integer.valueOf(itemId));
            // Бесконечным считается только count == -1. Конечное количество (например, 1 шт. из награды
            // за уровень) не означает, что оружие уже куплено навсегда: клиент §_-8f§ тоже считает его
            // неOwned и разрешает купить бесконечную версию в магазине (или выбрать наградой).
            return c != null && c.intValue() == -1;
        }
        return pStuff.contains(Integer.valueOf(itemId));
    }

    /** Выдаёт предмет в инвентарь и экипирует (аналог §_-t1W§.§_-V1E§ для наград/покупок). */
    private static void giveItem(int itemId) {
        int kind = GameCatalog.kindOf(itemId);
        if (kind == 0) {
            pWeapons.put(Integer.valueOf(itemId), Integer.valueOf(-1));
        } else if (kind == 1) {
            pStuff.add(Integer.valueOf(itemId));
            pHatId = itemId;
        } else {
            pStuff.add(Integer.valueOf(itemId));
            pArtifactId = itemId;
        }
    }

    private static int countOwnedAwardItems() {
        int count = 0;
        for (GameCatalog.Award aw : GameCatalog.awards) {
            int id = aw.itemId;
            int kind = GameCatalog.kindOf(id);
            if (kind == 0) {
                Integer c = pWeapons.get(Integer.valueOf(id));
                if (c != null && c.intValue() == -1) {
                    count++;
                }
            } else if (pStuff.contains(Integer.valueOf(id))) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------
    // Магазин, крафт, выбор экипировки
    // ------------------------------------------------------------------

    private static final class ShopLine {
        int id;
        int count;
        int moneyType;
        int qty;
        int unitCost;
        int kind;
        GameCatalog.Item item;
    }

    private static int readShortBE(byte[] data, int off) {
        return (short) (((data[off] & 0xFF) << 8) | (data[off + 1] & 0xFF));
    }

    private static byte[] md5Digest(byte[] payload) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            md.update(payload == null ? new byte[0] : payload);
            md.update(MD5_KEY.getBytes(StandardCharsets.UTF_8));
            return md.digest();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleBuyShopItems(byte[] payload) {
        List<ShopLine> lines = new ArrayList<ShopLine>();
        int fail = SHOP_SUCCESS;
        long totalMoney = 0;
        long totalReal = 0;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int n = in.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                in.readShort(); // длина структуры (12)
                ShopLine l = new ShopLine();
                l.id = in.readInt();
                l.count = in.readInt();
                l.moneyType = in.readInt();
                lines.add(l);
            }
        } catch (Exception e) {
            log("     BuyShopItems parse warning: " + e + " raw=" + hexPreview(payload, 64));
            fail = SHOP_ERROR;
        }
        List<int[]> resWeapons = new ArrayList<int[]>();
        List<Integer> resStuff = new ArrayList<Integer>();
        synchronized (STATE_LOCK) {
            if (fail == SHOP_SUCCESS && lines.isEmpty()) {
                fail = SHOP_ERROR;
            }
            if (fail == SHOP_SUCCESS) {
                for (ShopLine l : lines) {
                    GameCatalog.Item it = GameCatalog.item(l.id);
                    l.item = it;
                    // hideInShop скрывает предмет только из витрины магазина: базовые оружия
                    // покупаются из комнаты улучшений, а недостающая экипировка — из экрана крафта
                    // через тот же BuyShopItems (§_-42C§.§_-9O§). Награды за очки и предметы
                    // с ценой-заглушкой 99999 покупать нельзя.
                    if (it == null || GameCatalog.awardsById.containsKey(Integer.valueOf(l.id))) {
                        log("     BuyShopItems: item " + l.id + " not found or is an award item");
                        fail = SHOP_ERROR;
                        break;
                    }
                    l.kind = GameCatalog.kindOf(l.id);
                    if (l.kind != 0) {
                        if (pLevel < it.reqLevel) {
                            log("     BuyShopItems: item " + l.id + " requires level " + it.reqLevel + ", player level " + pLevel);
                            fail = SHOP_MIN_REQUIREMENTS;
                            break;
                        }
                        l.qty = 1;
                    } else if (it.infinite) {
                        l.qty = 1;
                    } else {
                        if (l.count <= 0 || l.count > 100) {
                            log("     BuyShopItems: item " + l.id + " bad count " + l.count);
                            fail = SHOP_ERROR;
                            break;
                        }
                        l.qty = l.count;
                    }
                    if (l.moneyType == MONEY_TYPE_REAL) {
                        l.unitCost = it.realprice;
                    } else if (l.moneyType == MONEY_TYPE_INGAME) {
                        l.unitCost = it.price;
                    } else {
                        log("     BuyShopItems: item " + l.id + " bad moneyType " + l.moneyType);
                        fail = SHOP_ERROR;
                        break;
                    }
                    if (l.unitCost <= 0 || l.unitCost >= 99999) {
                        log("     BuyShopItems: item " + l.id + " has invalid price " + l.unitCost + " for moneyType " + l.moneyType + " (not purchasable for this currency)");
                        fail = SHOP_ERROR;
                        break;
                    }
                    long lineCost = (long) l.unitCost * l.qty;
                    if (l.moneyType == MONEY_TYPE_REAL) {
                        totalReal += lineCost;
                    } else {
                        totalMoney += lineCost;
                    }
                }
            }
            if (fail == SHOP_SUCCESS) {
                Set<Integer> newStuff = new HashSet<Integer>();
                for (ShopLine l : lines) {
                    if (l.kind != 0) {
                        if (pStuff.contains(Integer.valueOf(l.id)) || !newStuff.add(Integer.valueOf(l.id))) {
                            log("     BuyShopItems: stuff " + l.id + " already owned");
                            fail = SHOP_MIN_REQUIREMENTS;
                            break;
                        }
                    } else if (l.item.infinite && isItemOwned(l.id)) {
                        log("     BuyShopItems: infinite weapon " + l.id + " already owned");
                        fail = SHOP_MIN_REQUIREMENTS;
                        break;
                    }
                }
            }
            if (fail == SHOP_SUCCESS) {
                if (totalReal > pRealMoney || totalMoney > pMoney) {
                    log("     BuyShopItems: not enough money: need money=" + totalMoney + " real=" + totalReal
                            + ", have money=" + pMoney + " real=" + pRealMoney);
                    fail = SHOP_NOT_ENOUGH_MONEY;
                }
            }
            if (fail == SHOP_SUCCESS) {
                pRealMoney -= (int) totalReal;
                pMoney -= (int) totalMoney;
                for (ShopLine l : lines) {
                    if (l.kind == 0) {
                        if (l.item.infinite) {
                            pWeapons.put(Integer.valueOf(l.id), Integer.valueOf(-1));
                            resWeapons.add(new int[] { l.id, -1 });
                        } else {
                            int cur = 0;
                            Integer cv = pWeapons.get(Integer.valueOf(l.id));
                            if (cv != null && cv.intValue() > 0) {
                                cur = cv.intValue();
                            }
                            pWeapons.put(Integer.valueOf(l.id), Integer.valueOf(cur + l.qty));
                            resWeapons.add(new int[] { l.id, l.qty });
                        }
                    } else {
                        pStuff.add(Integer.valueOf(l.id));
                        resStuff.add(Integer.valueOf(l.id));
                        if (l.kind == 1) {
                            pHatId = l.id;
                        } else {
                            pArtifactId = l.id;
                        }
                    }
                }
                saveProfile();
            }
            StringBuilder sb = new StringBuilder();
            for (ShopLine l : lines) {
                if (sb.length() > 0) {
                    sb.append("; ");
                }
                sb.append("id=").append(l.id).append(" count=").append(l.count)
                        .append(" moneyType=").append(l.moneyType).append(" qty=").append(l.qty).append(" unit=").append(l.unitCost);
            }
            log("     BuyShopItems: [" + sb + "] totalMoney=" + totalMoney + " totalReal=" + totalReal
                    + " -> result=" + fail + " money=" + pMoney + " realMoney=" + pRealMoney);
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(fail);
            out.writeShort(resWeapons.size());
            for (int i = 0; i < resWeapons.size(); i++) {
                out.writeShort(1);
                out.writeInt(resWeapons.get(i)[0]);
                out.writeInt(resWeapons.get(i)[1]);
            }
            out.writeShort(resStuff.size());
            for (int i = 0; i < resStuff.size(); i++) {
                out.writeShort(resStuff.get(i).intValue());
            }
            out.writeShort(0); // temporalStuff
            out.flush();
            return buildFrame(10003, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static boolean ownsWeapon(int weaponId) {
        Integer c = pWeapons.get(Integer.valueOf(weaponId));
        return c != null && c.intValue() != 0;
    }

    /** Есть ли в профиле рецепт, продолжающий путь дерева выше указанного (prev == up). */
    private static boolean hasCraftedChild(GameCatalog.Recipe r) {
        for (Integer rid : pRecipes) {
            GameCatalog.Recipe r2 = GameCatalog.recipes.get(rid);
            if (r2 != null && r2.prev == r.up) {
                return true;
            }
        }
        return false;
    }

    private static byte[] handleUpgradeWeapon(byte[] payload) {
        int recipeId = payload.length >= 2 ? readShortBE(payload, 0) : 0;
        int result = 1;
        synchronized (STATE_LOCK) {
            GameCatalog.Recipe r = GameCatalog.recipes.get(Integer.valueOf(recipeId));
            if (r == null) {
                log("     UpgradeWeapon: unknown recipeId=" + recipeId);
            } else if (pLevel < r.reqLevel) {
                log("     UpgradeWeapon: recipe " + recipeId + " requires level " + r.reqLevel + ", player level " + pLevel);
            } else if (!ownsWeapon(r.prev)) {
                log("     UpgradeWeapon: recipe " + recipeId + " (" + r.prev + " -> " + r.up + "): weapon " + r.prev + " not owned");
            } else if (ownsWeapon(r.up)) {
                log("     UpgradeWeapon: recipe " + recipeId + ": weapon " + r.up + " already owned");
            } else if (hasCraftedChild(r)) {
                log("     UpgradeWeapon: recipe " + recipeId + ": branch already continued in this tree");
            } else {
                long sum = 0;
                StringBuilder miss = new StringBuilder();
                for (int i = 0; i < r.reagentIds.length; i++) {
                    int id = r.reagentIds[i];
                    int amt = r.reagentAmounts[i];
                    int have = (id >= 0 && id < pReagentInv.length) ? pReagentInv[id] : 0;
                    int missing = Math.max(0, amt - have);
                    if (missing > 0) {
                        long c = (long) missing * GameCatalog.reagentPrice(id);
                        sum += c;
                        if (miss.length() > 0) {
                            miss.append(", ");
                        }
                        miss.append(id).append(": have ").append(have).append(" need ").append(amt).append(" (+").append(c).append(")");
                    }
                }
                int missingCost = (int) ((sum + 99L) / 100L); // Math.ceil(sum / 100)
                if (missingCost > pRealMoney) {
                    log("     UpgradeWeapon: recipe " + recipeId + " missing reagents cost=" + missingCost
                            + " realMoney=" + pRealMoney + " [" + miss + "] -> not enough real money");
                } else {
                    pRealMoney -= missingCost;
                    for (int i = 0; i < r.reagentIds.length; i++) {
                        int id = r.reagentIds[i];
                        if (id >= 0 && id < pReagentInv.length) {
                            pReagentInv[id] = Math.max(0, pReagentInv[id] - r.reagentAmounts[i]);
                        }
                    }
                    pWeapons.remove(Integer.valueOf(r.prev));
                    pWeapons.put(Integer.valueOf(r.up), Integer.valueOf(-1));
                    if (!pRecipes.contains(Integer.valueOf(recipeId))) {
                        pRecipes.add(Integer.valueOf(recipeId));
                    }
                    result = 0;
                    saveProfile();
                    log("     UpgradeWeapon: recipe " + recipeId + " (" + r.prev + " -> " + r.up + ") missingCost=" + missingCost
                            + " [" + miss + "] -> SUCCESS, realMoney=" + pRealMoney + " recipes=" + pRecipes);
                }
            }
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort((short) recipeId);
            out.writeShort((short) result);
            out.flush();
            return buildFrame(10086, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleDowngradeWeapon(byte[] payload) {
        int recipeId = payload.length >= 2 ? readShortBE(payload, 0) : 0;
        int result = 1;
        synchronized (STATE_LOCK) {
            GameCatalog.Recipe r = GameCatalog.recipes.get(Integer.valueOf(recipeId));
            if (r == null) {
                log("     DowngradeWeapon: unknown recipeId=" + recipeId);
            } else if (!pRecipes.contains(Integer.valueOf(recipeId)) || !ownsWeapon(r.up)) {
                log("     DowngradeWeapon: recipe " + recipeId + " (" + r.prev + " <- " + r.up + ") not crafted in profile, recipes=" + pRecipes + " weapons=" + pWeapons.keySet());
            } else if (hasCraftedChild(r)) {
                log("     DowngradeWeapon: recipe " + recipeId + ": there is a deeper crafted upgrade");
            } else if (pRealMoney < DOWNGRADE_REAL_MONEY_COST) {
                log("     DowngradeWeapon: not enough realMoney (" + pRealMoney + " < " + DOWNGRADE_REAL_MONEY_COST + ")");
            } else {
                pRealMoney -= DOWNGRADE_REAL_MONEY_COST;
                pRecipes.remove(Integer.valueOf(recipeId));
                pWeapons.remove(Integer.valueOf(r.up));
                pWeapons.put(Integer.valueOf(r.prev), Integer.valueOf(-1));
                StringBuilder refund = new StringBuilder();
                for (int i = 0; i < r.reagentIds.length; i++) {
                    int id = r.reagentIds[i];
                    int amount = (int) (r.reagentAmounts[i] * DOWNGRADE_REFUND_RATIO);
                    if (amount > 0 && id >= 0 && id < pReagentInv.length) {
                        pReagentInv[id] += amount;
                        if (refund.length() > 0) {
                            refund.append(", ");
                        }
                        refund.append(id).append(":+").append(amount);
                    }
                }
                result = 0;
                saveProfile();
                log("     DowngradeWeapon: recipe " + recipeId + " (" + r.prev + " <- " + r.up + ") -> SUCCESS refund=[" + refund
                        + "] realMoney=" + pRealMoney + " recipes=" + pRecipes);
            }
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort((short) recipeId);
            out.writeShort((short) result);
            out.flush();
            return buildFrame(10088, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleAssembleEquip(byte[] payload) {
        int familyId = payload.length >= 4 ? readShortBE(payload, 0) : 0;
        int moneyType = payload.length >= 4 ? readShortBE(payload, 2) : 0;
        int result = 1;
        int equipId = 0;
        synchronized (STATE_LOCK) {
            GameCatalog.Family f = GameCatalog.families.get(Integer.valueOf(familyId));
            if (f == null || f.craft == null) {
                log("     AssembleEquip: unknown familyId=" + familyId + " moneyType=" + moneyType);
            } else if (f.prefixIds == null || f.prefixIds.length == 0) {
                log("     AssembleEquip: family " + familyId + " has no prefixes");
            } else {
                int existing = -1;
                for (int pid : f.prefixIds) {
                    int eid = familyId + pid;
                    if (pStuff.contains(Integer.valueOf(eid))) {
                        existing = eid;
                        break;
                    }
                }
                boolean remake = existing != -1;
                GameCatalog.Cost priceCost = (remake && f.remake != null) ? f.remake : f.craft;
                GameCatalog.Cost reagCost = (!remake || f.remake == null || f.remake.reagentIds == null || f.remake.reagentIds.length == 0)
                        ? f.craft : f.remake;
                int price;
                if (moneyType == MONEY_TYPE_REAL) {
                    price = priceCost.realprice;
                } else if (moneyType == MONEY_TYPE_INGAME) {
                    price = priceCost.price;
                } else {
                    price = -1;
                }
                if (price < 0) {
                    log("     AssembleEquip: family " + familyId + " bad moneyType=" + moneyType);
                } else {
                    // Недостающие реагенты (id < 1000) можно компенсировать рубинами: клиент при оплате рубинами
                    // добавляет к цене round(Σ missing * reagentPrice / 100) (§_-G2R§.§_-7Z§, §_-Qj§.§_-NG§);
                    // при оплате игровыми деньгами кнопка доступна только когда всех реагентов хватает.
                    long sumMissing = 0;
                    StringBuilder missingSb = new StringBuilder();
                    boolean ok = true;
                    String reason = null;
                    for (int i = 0; i < reagCost.reagentIds.length; i++) {
                        int id = reagCost.reagentIds[i];
                        int amt = reagCost.reagentAmounts[i];
                        if (id >= 1000) {
                            if (!remake && !pStuff.contains(Integer.valueOf(id))) {
                                ok = false;
                                reason = "missing equipment reagent " + id;
                                break;
                            }
                        } else {
                            int have = (id >= 0 && id < pReagentInv.length) ? pReagentInv[id] : 0;
                            int missing = Math.max(0, amt - have);
                            if (missing > 0) {
                                sumMissing += (long) missing * GameCatalog.reagentPrice(id);
                                if (missingSb.length() > 0) {
                                    missingSb.append(", ");
                                }
                                missingSb.append(id).append(": have ").append(have).append(" need ").append(amt);
                            }
                        }
                    }
                    int missingFee = (int) ((sumMissing + 50L) / 100L); // Math.round(sum / 100)
                    if (ok && moneyType == MONEY_TYPE_INGAME && missingFee > 0) {
                        ok = false;
                        reason = "missing reagents for ingame-money craft (ruby fee would be " + missingFee + ") [" + missingSb + "]";
                    }
                    int totalPrice = price + (moneyType == MONEY_TYPE_REAL ? missingFee : 0);
                    if (!ok) {
                        log("     AssembleEquip: family " + familyId + " remake=" + remake + " requirements failed: " + reason);
                    } else if (moneyType == MONEY_TYPE_REAL && pRealMoney < totalPrice) {
                        log("     AssembleEquip: family " + familyId + " not enough realMoney: need " + totalPrice
                                + " (base " + price + " + missingFee " + missingFee + ") have " + pRealMoney);
                    } else if (moneyType == MONEY_TYPE_INGAME && pMoney < totalPrice) {
                        log("     AssembleEquip: family " + familyId + " not enough money: need " + totalPrice + " have " + pMoney);
                    } else {
                        if (remake) {
                            pStuff.remove(Integer.valueOf(existing));
                            if (pHatId == existing) {
                                pHatId = 0;
                            }
                            if (pArtifactId == existing) {
                                pArtifactId = 0;
                            }
                        }
                        for (int i = 0; i < reagCost.reagentIds.length; i++) {
                            int id = reagCost.reagentIds[i];
                            int amt = reagCost.reagentAmounts[i];
                            if (id >= 1000) {
                                if (!remake) {
                                    pStuff.remove(Integer.valueOf(id));
                                    if (pHatId == id) {
                                        pHatId = 0;
                                    }
                                    if (pArtifactId == id) {
                                        pArtifactId = 0;
                                    }
                                }
                            } else if (id >= 0 && id < pReagentInv.length) {
                                pReagentInv[id] = Math.max(0, pReagentInv[id] - amt);
                            }
                        }
                        if (moneyType == MONEY_TYPE_REAL) {
                            pRealMoney -= totalPrice;
                        } else {
                            pMoney -= totalPrice;
                        }
                        int pick = RANDOM.nextInt(f.prefixIds.length);
                        int prefixId = f.prefixIds[pick];
                        equipId = familyId + prefixId;
                        pStuff.add(Integer.valueOf(equipId));
                        if ("artifact".equals(f.kind) || equipId >= 2000) {
                            pArtifactId = equipId;
                        } else {
                            pHatId = equipId;
                        }
                        result = 0;
                        saveProfile();
                        log("     AssembleEquip: family=" + familyId + " kind=" + f.kind + " remake=" + remake
                                + " moneyType=" + moneyType + " price=" + totalPrice + " (base " + price + ", missingFee " + missingFee
                                + (missingSb.length() > 0 ? ", missing=[" + missingSb + "]" : "") + ")"
                                + " oldEquip=" + existing
                                + " -> SUCCESS equipId=" + equipId + " prefix=" + prefixId + "/" + f.prefixTypes[pick]
                                + " money=" + pMoney + " realMoney=" + pRealMoney);
                    }
                }
            }
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort((short) equipId);
            out.writeShort((short) familyId);
            out.writeShort((short) result);
            out.writeUTF(pSessionKey);
            out.flush();
            // Клиент вызывает SerializationUtils.checkSecure(ba, key) ПОСЛЕ readUTF; внутри isSecure
            // сбрасывает position=0 и хэширует все байты ByteArray кроме последних 16 (т.е. весь payload
            // вместе с UTF sessionKey) + MD5_KEY. Обычный MD5-трейлер от payload и есть то, что нужно.
            // Дополнительно checkSecure сверяет key с sessionKey main-соединения (SESSION_KEY).
            return buildFrame(10099, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleDistributePoints(byte[] payload) {
        int armorAdd = 0;
        int attackAdd = 0;
        int result = 1; // ERROR
        try {
            if (payload.length >= 8) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
                armorAdd = in.readInt();
                attackAdd = in.readInt();
            }
            synchronized (STATE_LOCK) {
                if (armorAdd < 0 || attackAdd < 0) {
                    result = 1;
                } else {
                    // Свободные очки = level*2 - armor - attack (см. §_-t1W§.§_-x1b§)
                    int available = Math.max(0, pLevel * 2 - pArmor - pAttack);
                    if (armorAdd + attackAdd > available) {
                        result = 2; // NOT_ENOUGH_POINTS
                    } else {
                        pArmor += armorAdd;
                        pAttack += attackAdd;
                        result = 0; // SUCCESS
                        saveProfile();
                    }
                }
                log("     DistributePoints: +armor=" + armorAdd + " +attack=" + attackAdd
                        + " -> result=" + result + " (armor=" + pArmor + ", attack=" + pAttack
                        + ", level=" + pLevel + ", freeBefore=" + Math.max(0, pLevel * 2 - pArmor - pAttack + (result == 0 ? armorAdd + attackAdd : 0)) + ")");
            }
        } catch (Exception e) {
            log("     DistributePoints parse warning: " + e + " raw=" + hexPreview(payload, 32));
        }
        return buildFrame(10015, new byte[] { (byte) ((result >> 8) & 0xFF), (byte) (result & 0xFF) }, false);
    }

    private static byte[] handleBuyReactionRate(byte[] payload) {
        synchronized (STATE_LOCK) {
            int count = 0;
            int result = 1; // ERROR
            try {
                if (payload.length >= 4) {
                    // Канонический serializeCommand: writeInt(reactionRateCount)
                    count = new DataInputStream(new ByteArrayInputStream(payload)).readInt();
                } else if (payload.length >= 1) {
                    count = payload[0] & 0xFF;
                }
                if (count >= 1 && count <= 120) {
                    // Цена в рубинах = floor(count / 3), как в §_-E1i§.§_-sM§ (§_-Q1D§(0, 1*count/3)).
                    int cost = count / 3;
                    if (pRealMoney < cost) {
                        result = SHOP_NOT_ENOUGH_MONEY; // 3
                    } else {
                        pRealMoney -= cost;
                        pReaction += count;
                        result = SHOP_SUCCESS; // 0
                        saveProfile();
                    }
                }
            } catch (Exception e) {
                log("     BuyReactionRate parse warning: " + e + " raw=" + hexPreview(payload, 16));
            }
            log("     BuyReactionRate: count=" + count + " cost=" + (count / 3) + " -> result=" + result
                    + " reaction=" + pReaction + " realMoney=" + pRealMoney + " raw=" + hexPreview(payload, 8));
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(baos);
                out.writeShort(result);
                out.writeInt(pReaction);       // reactionRateCount — новое суммарное значение реакции
                out.writeInt(pReaction / 10);  // reactionRateLevel (клиент не использует)
                out.flush();
                return buildFrame(10037, baos.toByteArray(), false);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    private static byte[] handleSetName(byte[] payload) {
        String requested = "";
        int result = 1; // ERROR
        int renameActsOut;
        String nameOut;
        synchronized (STATE_LOCK) {
            try {
                if (payload.length >= 2) {
                    requested = new DataInputStream(new ByteArrayInputStream(payload)).readUTF();
                }
            } catch (Exception e) {
                log("     SetName parse warning: " + e + " raw=" + hexPreview(payload, 48));
            }
            String trimmed = requested == null ? "" : requested.trim();
            boolean valid = trimmed.length() >= 1 && trimmed.length() <= 20;
            if (valid) {
                for (int i = 0; i < trimmed.length(); i++) {
                    char c = trimmed.charAt(i);
                    if (c < 0x20 || c == 0x7F) {
                        valid = false;
                        break;
                    }
                }
            }
            if (valid) {
                if (pRenameActs > 0) {
                    pRenameActs--;
                }
                pName = trimmed;
                result = 0;
                saveProfile();
            }
            renameActsOut = pRenameActs;
            nameOut = pName == null || pName.length() == 0 ? "Player" : pName;
            log("     SetName: requested=\"" + requested + "\" -> result=" + result
                    + " name=\"" + nameOut + "\" renameActs=" + renameActsOut
                    + " raw=" + hexPreview(payload, 32));
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(result);
            out.writeByte(renameActsOut & 0x7F); // readByte() в клиенте — держим в 0..127
            out.writeUTF(nameOut);
            out.flush();
            return buildFrame(10103, baos.toByteArray(), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleResetParameters(byte[] payload) {
        int moneyType = 0;
        int result = 1; // §_-as§/ResetParametersResult.ERROR
        try {
            if (payload.length >= 4) {
                moneyType = new DataInputStream(new ByteArrayInputStream(payload)).readInt();
            }
            synchronized (STATE_LOCK) {
                // §_-x4§.§_-e1E§ = Price(300 игровых, 3 рубина)
                int cost = moneyType == 0 ? 3 : (moneyType == 1 ? 300 : -1);
                if (cost < 0) {
                    result = 1;
                } else if ((moneyType == 0 && pRealMoney < cost) || (moneyType == 1 && pMoney < cost)) {
                    result = 3; // NOT_ENOUGH_MONEY
                } else {
                    if (moneyType == 0) {
                        pRealMoney -= cost;
                    } else {
                        pMoney -= cost;
                    }
                    pArmor = 0;
                    pAttack = 0;
                    result = 0; // SUCCESS
                    saveProfile();
                }
                log("     ResetParameters: moneyType=" + moneyType + " cost=" + cost + " -> result=" + result
                        + " armor=" + pArmor + " attack=" + pAttack + " freePoints=" + Math.max(0, pLevel * 2 - pArmor - pAttack)
                        + " money=" + pMoney + " realMoney=" + pRealMoney);
            }
        } catch (Exception e) {
            log("     ResetParameters parse warning: " + e + " raw=" + hexPreview(payload, 32));
        }
        return buildShortResultFrame(10016, result);
    }

    // ------------------------------------------------------------------
    // Команда: наём/увольнение/порядок (AddToGroup, RemoveFromGroup, ReorderGroup)
    // ------------------------------------------------------------------

    private static byte[] buildShortResultFrame(int cmdId, int result) {
        return new byte[] { (byte) 0xFF, (byte) ((cmdId >> 8) & 0xFF), (byte) (cmdId & 0xFF),
                0, 0, 0, 2, (byte) ((result >> 8) & 0xFF), (byte) (result & 0xFF) };
    }

    // §_-S28§: максимальный размер команды (включая игрока) по уровню:
    // 1..4 -> 1, 5..12 -> 2, 13..20 -> 3, 21..30 -> 4.
    private static int teamLimitForLevel(int level) {
        if (level <= 4) {
            return 1;
        }
        if (level <= 12) {
            return 2;
        }
        if (level <= 20) {
            return 3;
        }
        return 4;
    }

    private static int findTeamIndex(int id) {
        for (int i = 0; i < pTeam.size(); i++) {
            if (pTeam.get(i).id == id) {
                return i;
            }
        }
        return -1;
    }

    private static byte[] handleAddToGroup(byte[] payload) {
        int memberId = 0;
        int moneyType = 0;
        int memberType = 0;
        int prevId = 0;
        boolean active = true;
        try {
            if (payload.length >= 13) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
                memberId = in.readInt();
                moneyType = in.readShort();
                memberType = in.readShort();
                prevId = in.readInt();
                active = in.readByte() != 0;
            }
        } catch (Exception e) {
            log("     AddToGroup parse warning: " + e + " raw=" + hexPreview(payload, 32));
        }
        int result = 1; // §_-as§.ERROR
        synchronized (STATE_LOCK) {
            if (memberType == 4) { // §_-Y1i§.§_-9p§ — бот-наёмник
                GameCatalog.Merc merc = GameCatalog.mercs.get(Integer.valueOf(memberId));
                if (merc == null) {
                    log("     AddToGroup: unknown merc id=" + memberId);
                } else {
                    int existingIdx = findTeamIndex(memberId);
                    int prevIdx = prevId != 0 ? findTeamIndex(prevId) : -1;
                    int limit = teamLimitForLevel(pLevel);
                    if (existingIdx >= 0) {
                        result = 2; // MIN_REQUIREMENTS_ERROR: уже в команде
                        log("     AddToGroup: merc " + memberId + " already in team");
                    } else if (prevId != 0 && prevIdx < 0) {
                        result = 2;
                        log("     AddToGroup: replace target " + prevId + " not found in team");
                    } else if (prevId == 0 && (pTeam.size() + 1) >= limit) {
                        result = 2;
                        log("     AddToGroup: team is full: members=" + (pTeam.size() + 1) + " limit=" + limit + " (level " + pLevel + ")");
                    } else if (moneyType != 0 && moneyType != 1) {
                        result = 1;
                        log("     AddToGroup: bad moneyType=" + moneyType);
                    } else {
                        int cost = moneyType == 0 ? merc.realPrice : merc.price;
                        if ((moneyType == 0 && pRealMoney < cost) || (moneyType == 1 && pMoney < cost)) {
                            result = 3; // NOT_ENOUGH_MONEY
                            log("     AddToGroup: not enough money: need " + cost + " moneyType=" + moneyType
                                    + " (money=" + pMoney + ", realMoney=" + pRealMoney + ")");
                        } else {
                            if (moneyType == 0) {
                                pRealMoney -= cost;
                            } else {
                                pMoney -= cost;
                            }
                            TeamMember tm = new TeamMember();
                            tm.id = memberId;
                            tm.type = memberType;
                            tm.active = active;
                            if (prevIdx >= 0) {
                                pTeam.set(prevIdx, tm);
                            } else {
                                pTeam.add(tm);
                            }
                            result = 0; // §_-as§.SUCCESS
                            saveProfile();
                        }
                    }
                }
            } else {
                log("     AddToGroup: unsupported teamMemberType=" + memberType + " (only bots supported offline)");
            }
            log("     AddToGroup: memberId=" + memberId + " moneyType=" + moneyType + " memberType=" + memberType
                    + " prevId=" + prevId + " active=" + active + " -> result=" + result
                    + " money=" + pMoney + " realMoney=" + pRealMoney + " team=" + formatTeam());
        }
        return buildShortResultFrame(10013, result);
    }

    private static byte[] handleRemoveFromGroup(byte[] payload) {
        int profileId = 0;
        try {
            if (payload.length >= 4) {
                profileId = new DataInputStream(new ByteArrayInputStream(payload)).readInt();
            }
        } catch (Exception e) {
            log("     RemoveFromGroup parse warning: " + e);
        }
        int result = 1;
        synchronized (STATE_LOCK) {
            int idx = findTeamIndex(profileId);
            if (idx >= 0) {
                pTeam.remove(idx);
                result = 0;
                saveProfile();
            }
            log("     RemoveFromGroup: profileId=" + profileId + " -> result=" + result + " team=" + formatTeam());
        }
        return buildShortResultFrame(10014, result);
    }

    private static byte[] handleReorderGroup(byte[] payload) {
        List<Integer> order = new ArrayList<Integer>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int n = in.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                order.add(Integer.valueOf(in.readInt()));
            }
        } catch (Exception e) {
            log("     ReorderGroup parse warning: " + e);
        }
        int result = 0;
        synchronized (STATE_LOCK) {
            ArrayList<TeamMember> reordered = new ArrayList<TeamMember>();
            for (Integer idObj : order) {
                int id = idObj.intValue();
                int idx = findTeamIndex(id);
                if (idx >= 0) {
                    TeamMember tm = pTeam.get(idx);
                    boolean dup = false;
                    for (TeamMember x : reordered) {
                        if (x.id == tm.id) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        reordered.add(tm);
                    }
                }
            }
            pTeam.clear();
            pTeam.addAll(reordered);
            saveProfile();
            log("     ReorderGroup: order=" + order + " -> result=" + result + " team=" + formatTeam());
        }
        return buildShortResultFrame(1022, result);
    }

    private static String formatTeam() {
        StringBuilder sb = new StringBuilder();
        for (TeamMember tm : pTeam) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(tm.id).append(':').append(tm.type).append(':').append(tm.active ? "1" : "0")
                    .append(':').append(tm.hatId).append(':').append(tm.artifactId);
        }
        return sb.toString();
    }

    private static void parseTeamInto(String csv, List<TeamMember> out) {
        if (csv == null || csv.trim().length() == 0) {
            return;
        }
        String[] parts = csv.split(",");
        for (int i = 0; i < parts.length; i++) {
            String[] f = parts[i].trim().split(":");
            if (f.length < 2) {
                continue;
            }
            try {
                TeamMember tm = new TeamMember();
                tm.id = Integer.parseInt(f[0].trim());
                tm.type = Integer.parseInt(f[1].trim());
                tm.active = f.length < 3 || !"0".equals(f[2].trim());
                tm.hatId = f.length >= 4 ? Integer.parseInt(f[3].trim()) : 0;
                tm.artifactId = f.length >= 5 ? Integer.parseInt(f[4].trim()) : 0;
                out.add(tm);
            } catch (Exception ignored) {
            }
        }
    }

    private static byte[] handleSelectStuff(byte[] payload) {
        List<int[]> reqs = new ArrayList<int[]>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int n = in.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                in.readShort(); // длина структуры SelectStuffStructure (8)
                int profileId = in.readInt();
                int hatId = in.readShort();
                int artifactId = in.readShort();
                reqs.add(new int[] { profileId, hatId, artifactId });
            }
        } catch (Exception e) {
            log("     SelectStuff parse warning: " + e + " raw=" + hexPreview(payload, 64));
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            synchronized (STATE_LOCK) {
                out.writeShort(reqs.size());
                for (int i = 0; i < reqs.size(); i++) {
                    int profileId = reqs.get(i)[0];
                    int hatId = reqs.get(i)[1];
                    int artifactId = reqs.get(i)[2];
                    int resHat;
                    int outHat;
                    int resArt;
                    int outArt;
                    if (profileId == pId) {
                        if (hatId == 0) {
                            resHat = 0;
                            outHat = pHatId;
                        } else if (GameCatalog.kindOf(hatId) == 1 && pStuff.contains(Integer.valueOf(hatId))) {
                            pHatId = hatId;
                            resHat = 0;
                            outHat = hatId;
                        } else {
                            resHat = 1;
                            outHat = pHatId;
                        }
                        if (artifactId == 0) {
                            resArt = 0;
                            outArt = pArtifactId;
                        } else if (GameCatalog.kindOf(artifactId) == 2 && pStuff.contains(Integer.valueOf(artifactId))) {
                            pArtifactId = artifactId;
                            resArt = 0;
                            outArt = artifactId;
                        } else {
                            resArt = 1;
                            outArt = pArtifactId;
                        }
                        saveProfile();
                    } else {
                        int teamIdx = findTeamIndex(profileId);
                        GameCatalog.Merc merc = GameCatalog.mercs.get(Integer.valueOf(profileId));
                        if (teamIdx >= 0 && merc != null) {
                            TeamMember tm = pTeam.get(teamIdx);
                            // Для наёмников клиент §_-A2w§.save() шлёт 0, если надета стандартная шапка/артефакт
                            // наёмника; нестандартные id — из гардероба игрока (pStuff).
                            if (hatId == 0) {
                                tm.hatId = 0;
                                resHat = 0;
                                outHat = teamHatId(tm, merc);
                            } else if (GameCatalog.kindOf(hatId) == 1 && pStuff.contains(Integer.valueOf(hatId))) {
                                tm.hatId = hatId;
                                resHat = 0;
                                outHat = hatId;
                            } else {
                                resHat = 1;
                                outHat = teamHatId(tm, merc);
                            }
                            if (artifactId == 0) {
                                tm.artifactId = 0;
                                resArt = 0;
                                outArt = teamArtifactId(tm, merc);
                            } else if (GameCatalog.kindOf(artifactId) == 2 && pStuff.contains(Integer.valueOf(artifactId))) {
                                tm.artifactId = artifactId;
                                resArt = 0;
                                outArt = artifactId;
                            } else {
                                resArt = 1;
                                outArt = teamArtifactId(tm, merc);
                            }
                            saveProfile();
                        } else {
                            // Неизвестный profileId — оставляем прежнее эхо-поведение.
                            resHat = 0;
                            outHat = hatId;
                            resArt = 0;
                            outArt = artifactId;
                        }
                    }
                    out.writeShort(1);
                    out.writeInt(profileId);
                    out.writeShort((short) resHat);
                    out.writeShort((short) outHat);
                    out.writeShort((short) resArt);
                    out.writeShort((short) outArt);
                    log("     SelectStuff: profileId=" + profileId + " req hat=" + hatId + " artifact=" + artifactId
                            + " -> hat res=" + resHat + " id=" + outHat + ", artifact res=" + resArt + " id=" + outArt);
                }
            }
            out.flush();
            return buildFrame(10022, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static int[] findRace(int raceId) {
        for (int[] r : RACES) {
            if (r[0] == raceId) {
                return r;
            }
        }
        return null;
    }

    /**
     * BuyRace (36, C→S): short raceId, short moneyType (0 — рубины, 1 — фузы).
     * Ответ BuyRaceResult (10028, с MD5): short result; StructureArray<CostStructure> cost
     * (short marker, short currencyType, int itemId, int value); UTF sessionKey; short raceId; short races.
     * Клиентский §_-A2w§/RaceRoom: при SUCCESS ставит расу в профиль и сам списывает цену;
     * сервер проверяет уровень/цену/валюту, меняет pRaceId и сохраняет профиль.
     */
    private static byte[] handleBuyRace(byte[] payload) {
        int raceId = 0;
        int moneyType = 0;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            raceId = in.readShort();
            moneyType = in.readShort();
        } catch (Exception e) {
            log("     BuyRace parse warning: " + e + " raw=" + hexPreview(payload, 32));
        }
        int result = SHOP_ERROR;
        int charged = 0;
        int racesCount = 0;
        synchronized (STATE_LOCK) {
            int[] info = findRace(raceId);
            if (info == null) {
                log("     BuyRace: unknown raceId=" + raceId + " -> ERROR");
                result = SHOP_ERROR;
            } else if (raceId == pRaceId) {
                log("     BuyRace: race " + raceId + " is already selected -> MIN_REQUIREMENTS");
                result = SHOP_MIN_REQUIREMENTS;
            } else if (pLevel < info[3]) {
                log("     BuyRace: race " + raceId + " requires level " + info[3] + ", player level " + pLevel + " -> MIN_REQUIREMENTS");
                result = SHOP_MIN_REQUIREMENTS;
            } else if (moneyType != MONEY_TYPE_REAL && moneyType != MONEY_TYPE_INGAME) {
                log("     BuyRace: race " + raceId + " bad moneyType=" + moneyType + " -> ERROR");
                result = SHOP_ERROR;
            } else {
                int cost = moneyType == MONEY_TYPE_REAL ? info[2] : info[1];
                if ((moneyType == MONEY_TYPE_REAL && pRealMoney < cost)
                        || (moneyType == MONEY_TYPE_INGAME && pMoney < cost)) {
                    log("     BuyRace: race " + raceId + " not enough money: need " + cost + " moneyType=" + moneyType
                            + " (money=" + pMoney + ", realMoney=" + pRealMoney + ") -> NOT_ENOUGH_MONEY");
                    result = SHOP_NOT_ENOUGH_MONEY;
                } else {
                    if (moneyType == MONEY_TYPE_REAL) {
                        pRealMoney -= cost;
                    } else {
                        pMoney -= cost;
                    }
                    pRaceId = raceId;
                    charged = cost;
                    result = SHOP_SUCCESS;
                    saveProfile();
                }
            }
            log("     BuyRace: raceId=" + raceId + " moneyType=" + moneyType + " cost=" + charged
                    + " -> result=" + result + " raceNow=" + pRaceId + " money=" + pMoney + " realMoney=" + pRealMoney);
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(result);
            if (result == SHOP_SUCCESS) {
                // StructureArray<CostStructure>: count=1, marker=1, currencyType, itemId, value
                out.writeShort(1);
                out.writeShort(1);
                out.writeShort((short) moneyType);
                out.writeInt(raceId);
                out.writeInt(charged);
            } else {
                out.writeShort(0);
            }
            out.writeUTF(pSessionKey == null ? SESSION_KEY : pSessionKey);
            out.writeShort((short) raceId);
            out.writeShort((short) racesCount);
            out.flush();
            return buildFrame(10028, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleSyncInvestedAwardPoints(byte[] payload) {
        String sessionKey = "";
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            sessionKey = in.readUTF();
        } catch (Exception e) {
            log("     SyncInvestedAwardPoints parse warning: " + e);
        }
        int owned;
        synchronized (STATE_LOCK) {
            owned = countOwnedAwardItems();
            log("     SyncInvestedAwardPoints: sessionKey=" + sessionKey + " ownedAwards=" + owned + " savedInvested=" + pInvestedAwardPoints);
            if (pInvestedAwardPoints != owned) {
                pInvestedAwardPoints = owned;
                saveProfile();
            }
        }
        return buildFrame(10041, new byte[] { (byte) (owned & 0xFF) }, false);
    }

    // ------------------------------------------------------------------
    // Бесплатные донат-покупки (GoogleValidateInappPurchase 103, GetDividend 133)
    // ------------------------------------------------------------------

    private static byte[] concatFrames(byte[]... frames) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            for (int i = 0; i < frames.length; i++) {
                if (frames[i] != null) {
                    baos.write(frames[i]);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return baos.toByteArray();
    }

    private static byte[] buildVerifyPaymentFrame(int moneyType, String item, int count,
                                                  int result, int subscriptionExpirySeconds, String transactionId) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort((short) moneyType);
            out.writeUTF(item == null ? "" : item);
            out.writeInt(count);
            out.writeUTF(pSessionKey);
            out.writeShort((short) result);
            out.writeInt(subscriptionExpirySeconds);
            out.writeUTF(transactionId == null ? "" : transactionId);
            out.flush();
            return buildFrame(10020, baos.toByteArray(), true);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] buildOpenDepositFrame(DepositData dep, int firstPart) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(0); // result/ignored short (клиент читает и игнорирует)
            writeDepositStructure(out, dep);
            out.writeInt(firstPart);
            out.writeUTF(pSessionKey);
            out.flush();
            return buildFrame(10132, baos.toByteArray(), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] buildBuyVipFrame() {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(0); // result/ignored short (клиент читает и игнорирует)
            writeRentedItemsStructureData(out, pVipExpiryTime);
            out.writeByte((byte) (pRenameActs & 0x7F));
            out.writeUTF(pSessionKey);
            out.flush();
            return buildFrame(10130, baos.toByteArray(), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] handleGoogleValidateInappPurchase(byte[] payload) {
        String productId = "";
        boolean isSubscription = false;
        String purchaseToken = "";
        String sessionKey = "";
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            productId = safeReadUTF(in, "");
            try {
                isSubscription = in.readBoolean();
            } catch (Exception ignored) {
            }
            purchaseToken = safeReadUTF(in, "");
            sessionKey = safeReadUTF(in, "");
        } catch (Exception e) {
            log("     GoogleValidateInappPurchase parse warning: " + e + " raw=" + hexPreview(payload, 64));
        }
        String tx = "free-" + (gPaymentSeq++);
        PayProduct p = PAY_PRODUCTS.get(productId);
        log("     GoogleValidateInappPurchase: product=" + productId + " subscription=" + isSubscription
                + " tokenLen=" + purchaseToken.length() + " sessionKey=" + sessionKey);
        if (p == null) {
            log("     GoogleValidateInappPurchase: unknown product '" + productId + "' -> ERROR");
            return buildVerifyPaymentFrame(0, productId, 0, 1, 0, "");
        }
        switch (p.kind) {
            case PAY_KIND_CURRENCY: {
                int total = p.count + p.bonus;
                if (p.moneyType == MONEY_TYPE_REAL) {
                    pRealMoney += total;
                } else {
                    pMoney += total;
                }
                saveProfile();
                log("     FREE purchase: product=" + productId + " moneyType=" + p.moneyType + " +" + total
                        + " -> money=" + pMoney + " realMoney=" + pRealMoney);
                return buildVerifyPaymentFrame(p.moneyType, productId, total, 0, 0, tx);
            }
            case PAY_KIND_DEPOSIT: {
                refreshDeposits();
                if (pDeposits.size() >= MAX_DEPOSITS) {
                    log("     FREE deposit: limit " + MAX_DEPOSITS + " reached -> ERROR");
                    return buildVerifyPaymentFrame(p.moneyType, productId, 0, 1, 0, "");
                }
                int base = p.count / 5;
                int firstPart = base;
                DepositData dep = new DepositData();
                dep.moneyType = p.moneyType;
                dep.dividendsByDays = new int[] { base, base, base, base, base + p.bonus };
                dep.startDate = nowSeconds();
                dep.progress = 1; // первая выплата (firstPart) уже выдана при открытии
                dep.lastCollectDay = todayEpochDay();
                dep.todayDividend = 0;
                pDeposits.add(dep);
                if (p.moneyType == MONEY_TYPE_REAL) {
                    pRealMoney += firstPart;
                } else {
                    pMoney += firstPart;
                }
                saveProfile();
                log("     FREE deposit opened: product=" + productId + " moneyType=" + p.moneyType
                        + " total=" + (p.count + p.bonus) + " firstPart=" + firstPart
                        + " days=" + Arrays.toString(dep.dividendsByDays) + " deposits=" + pDeposits.size()
                        + " money=" + pMoney + " realMoney=" + pRealMoney);
                byte[] extra = buildOpenDepositFrame(dep, firstPart);
                byte[] verify = buildVerifyPaymentFrame(p.moneyType, productId, p.count + p.bonus, 0, 0, tx);
                return concatFrames(extra, verify);
            }
            case PAY_KIND_VIP: {
                int now = nowSeconds();
                long base = Math.max(now, pVipExpiryTime);
                long exp = base + (long) p.days * 86400L;
                pVipExpiryTime = (int) Math.min(Integer.MAX_VALUE, exp);
                saveProfile();
                log("     FREE VIP: product=" + productId + " days=" + p.days + " activeUntil=" + pVipExpiryTime
                        + " weapons=" + vipWeaponIds().length + " renameAct=" + pRenameActs);
                byte[] extra = buildBuyVipFrame();
                byte[] verify = buildVerifyPaymentFrame(0, productId, 1, 0, p.days * 86400, tx);
                return concatFrames(extra, verify);
            }
            case PAY_KIND_RENAME: {
                log("     FREE purchase: product=rename");
                return buildVerifyPaymentFrame(0, productId, 1, 0, 0, tx);
            }
            case PAY_KIND_STICKER: {
                log("     FREE purchase: product=" + productId + " (stickers)");
                return buildVerifyPaymentFrame(0, productId, 1, 0, 0, tx);
            }
            default: {
                log("     GoogleValidateInappPurchase: unhandled kind for '" + productId + "' -> ERROR");
                return buildVerifyPaymentFrame(0, productId, 0, 1, 0, "");
            }
        }
    }

    private static byte[] handleGetDividend() {
        refreshDeposits();
        long today = todayEpochDay();
        int money = 0;
        int realMoney = 0;
        for (int i = pDeposits.size() - 1; i >= 0; i--) {
            DepositData d = pDeposits.get(i);
            if (d == null) {
                pDeposits.remove(i);
                continue;
            }
            if (d.todayDividend > 0) {
                if (d.moneyType == MONEY_TYPE_REAL) {
                    realMoney += d.todayDividend;
                } else {
                    money += d.todayDividend;
                }
                int paid = d.todayDividend;
                d.progress++;
                d.lastCollectDay = today;
                d.todayDividend = 0;
                log("     GetDividend: deposit moneyType=" + d.moneyType + " progress=" + d.progress
                        + " paid=" + paid);
                if (d.progress >= 5) {
                    pDeposits.remove(i);
                }
            }
        }
        if (money != 0 || realMoney != 0) {
            pMoney += money;
            pRealMoney += realMoney;
            saveProfile();
        }
        log("     GetDividend: money=+" + money + " realMoney=+" + realMoney
                + " depositsLeft=" + pDeposits.size() + " moneyNow=" + pMoney + " realMoneyNow=" + pRealMoney);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(0); // Result.SUCCESS
            out.writeInt(money);
            out.writeInt(realMoney);
            out.writeUTF(pSessionKey);
            out.flush();
            return buildFrame(10133, baos.toByteArray(), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // ------------------------------------------------------------------
    // Payload parsing
    // ------------------------------------------------------------------

    private static String safeReadUTF(DataInputStream in, String fallback) {
        try {
            return in.readUTF();
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int[] readIntArray(DataInputStream in) throws IOException {
        int n = in.readUnsignedShort();
        int[] a = new int[n];
        for (int i = 0; i < n; i++) {
            a[i] = in.readInt();
        }
        return a;
    }

    private static void writeIntArray(DataOutputStream out, List<Integer> list) throws IOException {
        out.writeShort(list.size());
        for (int i = 0; i < list.size(); i++) {
            out.writeInt(list.get(i).intValue());
        }
    }

    private static void writeIntArray(DataOutputStream out, int[] a) throws IOException {
        out.writeShort(a.length);
        for (int i = 0; i < a.length; i++) {
            out.writeInt(a[i]);
        }
    }

    private static void parseLoginRequest(byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            String id = in.readUTF();
            String referrerId = in.readUTF();
            String authKey = in.readUTF();
            int version = in.readInt();
            int idsCount = in.readShort();
            for (int i = 0; i < idsCount; i++) {
                in.readUTF();
            }
            int socialCode = in.readByte();
            int paramsCount = in.readShort();
            StringBuilder params = new StringBuilder();
            for (int i = 0; i < paramsCount; i++) {
                if (i > 0) {
                    params.append(", ");
                }
                params.append(in.readUTF());
            }
            log("     login: id=" + id + " referrer=" + referrerId + " version=" + version
                    + " socialCode=" + socialCode + " params=[" + params + "] authKeyLen=" + authKey.length());
        } catch (Exception e) {
            log("     login parse warning: " + e);
        }
    }

    private static void parseCheatDetected(byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            String sessionKey = in.readUTF();
            short banType = in.readShort();
            String banNote = in.readUTF();
            log("     CheatDetected: sessionKey=" + sessionKey + " banType=" + banType + " note=" + banNote);
        } catch (Exception e) {
            log("     CheatDetected parse warning: " + e + " raw=" + hexPreview(payload, 64));
        }
    }

    private static void parseCrashLog(byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            String platform = in.readUTF();
            String userId = in.readUTF();
            String text = in.readUTF();
            log("     CrashLog: platform=" + platform + " userId=" + userId);
            log("     --- crash text begin ---");
            for (String line : text.split("\n")) {
                log("     | " + line);
            }
            log("     --- crash text end ---");
        } catch (Exception e) {
            log("     CrashLog parse warning: " + e + " raw=" + hexPreview(payload, 128));
        }
    }

    private static byte[] buildStartBattleResultPayload(byte[] requestPayload) {
        try {
            int missionId = 0;
            if (requestPayload.length >= 2) {
                missionId = new DataInputStream(new ByteArrayInputStream(requestPayload)).readShort();
            }
            int battleId;
            synchronized (STATE_LOCK) {
                battleId = nextBattleId++;
            }
            log("     StartBattle: missionId=" + missionId + " -> battleId=" + battleId);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeInt(battleId);
            out.writeShort(0); // ByteVector reagentsForBattle: empty
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] buildEndBattleResultPayload(byte[] requestPayload) {
        int result = 0;
        int battleId = 0;
        int missionId = 0;
        int expBonus = 0;
        int type = 0;
        String sessionKey = pSessionKey;
        StringBuilder reagentIds = new StringBuilder();
        List<Integer> collectedReagents = new ArrayList<Integer>();
        List<int[]> usedItems = new ArrayList<int[]>();
        StringBuilder itemsLog = new StringBuilder();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(requestPayload));
            result = in.readInt();                 // uint result (result.value + battleId)
            type = in.readShort();
            expBonus = in.readInt();
            battleId = in.readInt();
            missionId = in.readShort();
            int itemsCount = in.readUnsignedShort();
            for (int i = 0; i < itemsCount; i++) {
                in.readShort();                    // structure marker
                int weaponId = in.readInt();       // weapon id
                int weaponCount = in.readInt();    // сколько раз использовано (WeaponStructure.count)
                if (weaponId >= 0 && weaponCount > 0) {
                    usedItems.add(new int[] { weaponId, weaponCount });
                    if (itemsLog.length() > 0) {
                        itemsLog.append(',');
                    }
                    itemsLog.append(weaponId).append('x').append(weaponCount);
                }
            }
            short banType = in.readShort();
            String banNote = in.readUTF();
            int reagentCount = in.readUnsignedShort();
            for (int i = 0; i < reagentCount; i++) {
                int reagent = in.readByte() & 0xFF;
                collectedReagents.add(Integer.valueOf(reagent));
                if (reagentIds.length() > 0) {
                    reagentIds.append(',');
                }
                reagentIds.append(reagent);
            }
            short fakeByteArraySize = in.readShort();
            short totalTurnsCount = in.readShort();
            int totalDamageToPlayer = in.readInt();
            int totalDamageToBoss = in.readInt();
            int usedCount = in.readUnsignedShort();
            for (int i = 0; i < usedCount; i++) {
                in.readShort();
                in.readInt();
                in.readInt();
            }
            sessionKey = in.readUTF();
            int resultValue = result - battleId;
            log("     EndBattle: resultField=" + result + " resultValue=" + resultValue
                    + " type=" + type + " expBonus=" + expBonus
                    + " battleId=" + battleId + " missionId=" + missionId + " items=" + itemsCount + "[" + itemsLog + "]"
                    + " banType=" + banType + " banNote=" + banNote + " collectedReagents=[" + reagentIds + "]"
                    + " fakeSize=" + fakeByteArraySize + " turns=" + totalTurnsCount
                    + " dmgPlayer=" + totalDamageToPlayer + " dmgBoss=" + totalDamageToBoss
                    + " usedItems=" + usedCount + " sessionKey=" + sessionKey);
            updateProfileAfterBattle(resultValue, missionId, type, expBonus, collectedReagents, usedItems);
        } catch (Exception e) {
            log("     EndBattle parse warning: " + e + " raw=" + hexPreview(requestPayload, 80));
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(0); // valid = OK
            out.writeInt(result);
            out.writeInt(battleId);
            out.writeShort((short) missionId);
            out.writeUTF(sessionKey == null ? pSessionKey : sessionKey);
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    // §_-Y0§.§_-B2p§(result, type): опыт за бой.
    private static int rewardExp(int resultValue, int type) {
        if (resultValue == 1) {          // WINNER
            if (type == 1) return 12;    // TYPE_HIGH_LEVEL
            if (type == 2) return 8;     // TYPE_LOW_LEVEL
            return 10;                   // TYPE_MY_LEVEL (0)
        }
        if (resultValue == 0) {          // DRAW_GAME
            if (type == 1) return 8;
            if (type == 2) return 4;
            return 5;
        }
        if (resultValue == -1) return 3; // NOT_WINNER
        return 0;
    }

    // §_-Y0§.§_-O28§(result, type): деньги за бой.
    private static int rewardMoney(int resultValue, int type) {
        if (resultValue == 1) {          // WINNER
            if (type == 1) return 50;
            if (type == 2) return 30;
            return 40;
        }
        if (resultValue == 0) {          // DRAW_GAME
            if (type == 1) return 30;
            if (type == 2) return 20;
            return 25;
        }
        if (resultValue == -1) return 5; // NOT_WINNER
        return 0;
    }

    /**
     * Повторяет §_-t1W§.§_-M2c§: добавляет опыт и делает НЕ БОЛЕЕ ОДНОГО
     * повышения уровня за бой (как клиент), с порогами из §_-S28§.
     */
    private static boolean applyExperienceLikeClient(int gainedExp) {
        pExperience += gainedExp;
        int level = pLevel;
        if (level < 1) {
            level = 1;
        }
        if (level > MAX_LEVEL) {
            level = MAX_LEVEL;
        }
        int threshold = LEVEL_EXP[level];
        if (pExperience >= threshold) {
            if (level + 1 <= MAX_LEVEL) {
                pLevel = level + 1;
                pExperience -= threshold;
                applyLevelUpRewards(pLevel);
                return true;
            } else {
                pLevel = MAX_LEVEL;
                pExperience = threshold;
            }
        }
        return false;
    }

    /**
     * Возвращает базовое оружие (корень дерева улучшений) для рецепта из GameCatalog.
     * Рецепты уровня 1 ссылаются на базовое оружие (id < 300), следующие — на результат предыдущего рецепта.
     */
    private static int recipeTreeBase(int recipeId) {
        HashSet<Integer> seen = new HashSet<Integer>();
        int cur = recipeId;
        while (seen.add(Integer.valueOf(cur))) {
            GameCatalog.Recipe r = GameCatalog.recipes.get(Integer.valueOf(cur));
            if (r == null) {
                return -1;
            }
            int parentRecipe = -1;
            for (GameCatalog.Recipe other : GameCatalog.recipes.values()) {
                if (other.id != r.id && other.up == r.prev) {
                    parentRecipe = other.id;
                    break;
                }
            }
            if (parentRecipe < 0) {
                return r.prev;
            }
            cur = parentRecipe;
        }
        return -1;
    }

    /** Аналог клиентского §_-8f§(id): оружие уже бесконечное или открыто дерево крафта с этим базовым оружием. */
    private static boolean isLevelRewardOwned(int weaponId) {
        Integer cur = pWeapons.get(Integer.valueOf(weaponId));
        if (cur != null && cur.intValue() == -1) {
            return true;
        }
        int baseId = weaponId;
        GameCatalog.Item it = GameCatalog.items.get(Integer.valueOf(weaponId));
        if (it != null && it.refId > 0) {
            baseId = it.refId;
            Integer baseCur = pWeapons.get(Integer.valueOf(baseId));
            if (baseCur != null && baseCur.intValue() == -1) {
                return true;
            }
        }
        for (int i = 0; i < pRecipes.size(); i++) {
            int rid = pRecipes.get(i).intValue();
            if (recipeTreeBase(rid) == baseId) {
                return true;
            }
        }
        return false;
    }

    /**
     * Награды за повышение уровня (как §_-02p§.§_-E20§ + LevelUpDialog + BattleController.§_-oK§/§_-9m§):
     * оружие выдаётся конечным количеством (count>0, даже если в магазине оно infinite), только если
     * у игрока нет бесконечной версии/дерева крафта (§_-8f§) и текущее количество < 10 (§_-M1G§);
     * новое количество = текущее + награда (клиент не обрезает до 10). На 5 уровне — бесплатный наёмник -1.
     */
    private static void applyLevelUpRewards(int newLevel) {
        if (newLevel < 2 || newLevel > MAX_LEVEL) {
            return;
        }
        int[] rw = LEVEL_UP_REWARD_WEAPONS[newLevel];
        List<String> granted = new ArrayList<String>();
        for (int i = 0; i + 1 < rw.length; i += 2) {
            int id = rw[i];
            int add = rw[i + 1];
            if (add <= 0) {
                continue;
            }
            if (isLevelRewardOwned(id)) {
                continue;
            }
            Integer curObj = pWeapons.get(Integer.valueOf(id));
            int cur = curObj == null ? 0 : curObj.intValue();
            if (cur < 0 || cur >= 10) {
                continue;
            }
            int now = cur + add;
            pWeapons.put(Integer.valueOf(id), Integer.valueOf(now));
            granted.add(id + "x" + add + "(" + cur + "->" + now + ")");
        }
        boolean freeMerc = false;
        if (newLevel == 5) {
            int teamMembers = 0;
            for (TeamMember tm : pTeam) {
                if (GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                    teamMembers++;
                }
            }
            if (teamMembers == 0 && GameCatalog.mercs.containsKey(Integer.valueOf(FREE_LEVEL5_MERC_ID))
                    && findTeamIndex(FREE_LEVEL5_MERC_ID) < 0) {
                TeamMember tm = new TeamMember();
                tm.id = FREE_LEVEL5_MERC_ID;
                tm.type = 4; // §_-9p§ — бот-наёмник
                tm.active = true;
                pTeam.add(tm);
                freeMerc = true;
            }
        }
        log("     LevelUpRewards: level=" + newLevel + " weapons=" + granted + " freeMerc=" + freeMerc);
    }

    /**
     * Ежедневные награды дневных лидербордов: шапки за места (1-е место — ELITE-шапка в каждой из 6 категорий:
     * 0 — общий, 1 — ставка 15, 2 — ставка 50, 3 — ставка 300, 4 — 3×3, 7 — 2×2). В оффлайне игрок один,
     * поэтому при рейтинге >= 500 он занимает 1-е место и раз в день (по локальной дате) получает шапки.
     */
    private static void applyDailyRatingAwards() {
        long today = java.time.LocalDate.now().toEpochDay();
        if (pLastRatingAwardDay == today) {
            return;
        }
        if (pRating < RATING_AWARD_MIN) {
            log("     Daily rating awards: rating " + pRating + " < " + RATING_AWARD_MIN
                    + " (not in top-50), no awards for day " + today);
            return;
        }
        List<Integer> granted = new ArrayList<Integer>();
        for (int hatId : DAILY_RATING_HATS_PLACE1) {
            if (!pStuff.contains(Integer.valueOf(hatId))) {
                pStuff.add(Integer.valueOf(hatId));
                granted.add(Integer.valueOf(hatId));
            }
        }
        pLastRatingAwardDay = today;
        saveProfile();
        log("     Daily rating awards (day " + today + ", place 1, rating " + pRating
                + "): grantedHats=" + granted + " (already owned: " + (DAILY_RATING_HATS_PLACE1.length - granted.size()) + ")");
    }

    private static void updateProfileAfterBattle(int resultValue, int missionId, int type, int expBonus, List<Integer> collectedReagents, List<int[]> usedItems) {
        synchronized (STATE_LOCK) {
            // Опыт — стандартный клиентский (§_-Y0§.§_-B2p§: победа 10/12/8 в зависимости от типа боя).
            int baseExp = rewardExp(resultValue, type);
            int baseMoney;
            int rubyGain = 0;
            if (resultValue == 1 && missionId > 0) {
                // Победа в миссии (missionId > 0): 1 рубин + 1 случайный материал (реагент) + 1 эмблема
                // (эмблема — для сюжетных/боссовых 1..100, см. ниже). Деньги за миссию — как раньше 800+50*level.
                int lvl = Math.max(1, Math.min(MAX_LEVEL, pLevel));
                baseMoney = 800 + 50 * lvl;
                rubyGain = 1;
            } else {
                baseMoney = rewardMoney(resultValue, type);
            }
            int gainedExp = baseExp + Math.max(0, expBonus);
            boolean leveledUp = applyExperienceLikeClient(gainedExp);
            int moneyGain = baseMoney + (leveledUp ? LEVEL_UP_MONEY_REWARD : 0);
            pMoney += moneyGain;
            pRealMoney += rubyGain;

            // Босс уже был пройден до этого боя (id <= текущего прогресса) — значит, это перепрохождение.
            boolean bossAlreadyCompleted = missionId > 0 && missionId < 101 && missionId <= pCurSoloMissionId;
            int ratingDelta = 0;
            if (resultValue == 1) {
                if (missionId >= 101) {
                    // Кооперативные боссы (§_-02V§, offset 100): прогресс coop-миссий.
                    pCurCooperativeMissionId = Math.max(pCurCooperativeMissionId, missionId);
                    ratingDelta = 20;
                } else if (missionId > 0) {
                    // Сюжетные/боссовые миссии: не откатываем прогресс назад
                    // (например, у супербосса missionIds = [bossId1, bossId2], в EndBattle уходит missionId=bossId1).
                    pCurSoloMissionId = Math.max(pCurSoloMissionId, missionId);
                    ratingDelta = 10;
                } else if (missionId == 0) {
                    // Бой с ботом (вкладка «Мультиплеер»/ставки, локальный бой §_-v1k§.§_-O2Y§, missionIds=[0]):
                    // рейтинг меняется как в рейтинговом бою, с учётом сложности (type: 0 — свой уровень, 1 — выше, 2 — ниже).
                    ratingDelta = type == 1 ? 15 : (type == 2 ? 5 : 10);
                } else {
                    // Обучающие миссии (-1..-5): рейтинг не меняем.
                    pCurSoloMissionId = missionId;
                }
            } else if (resultValue == -1) {
                if (missionId > 0) {
                    // Поражение в сюжетной/боссовой миссии немного снижает рейтинг (не ниже 0).
                    ratingDelta = -(missionId >= 101 ? 10 : 5);
                } else if (missionId == 0) {
                    ratingDelta = -(type == 1 ? 10 : (type == 2 ? 3 : 5));
                }
            }
            if (ratingDelta != 0) {
                pRating = Math.max(0, pRating + ratingDelta);
            }
            // «Эмблема Вормикс» (реагент 50): в оригинале даётся за супербоссов и кооп-боссов;
            // в оффлайне выдаём 1 шт. за победу над ботом (missionId=0) или одиночным боссом/миссией (1..100).
            int medalGain = 0;
            if (resultValue == 1 && (missionId == 0 || (missionId > 0 && missionId < 101))) {
                if (REAGENT_WORMIX_BADGE >= 0 && REAGENT_WORMIX_BADGE < pReagentInv.length) {
                    pReagentInv[REAGENT_WORMIX_BADGE]++;
                    medalGain = 1;
                }
            }
            // Материал-реагент: +1 случайный материал за победу в любой миссии (missionId > 0) —
            // и при первом прохождении, и при перепрохождении.
            int bonusReagent = -1;
            if (resultValue == 1 && missionId > 0) {
                int pick = BONUS_REAGENT_IDS[RANDOM.nextInt(BONUS_REAGENT_IDS.length)];
                if (pick >= 0 && pick < pReagentInv.length) {
                    pReagentInv[pick]++;
                    bonusReagent = pick;
                }
            }
            if (collectedReagents != null && collectedReagents.size() > 0) {
                for (Integer r : collectedReagents) {
                    int id = r.intValue();
                    if (id >= 0 && id < pReagentInv.length) {
                        pReagentInv[id]++;
                    }
                }
            }
            // Расходуемые оружия: клиент в EndBattle.items присылает, сколько раз за бой использовано
            // конечных зарядов (WeaponStructure id/count); списываем их с профиля (бесконечные -1 не трогаем).
            int usedDeducted = deductUsedItems(usedItems);
            log("     BattleRewards: baseExp=" + baseExp + " expBonus=" + Math.max(0, expBonus)
                    + " gainedExp=" + gainedExp + " baseMoney=" + baseMoney
                    + " leveledUp=" + leveledUp + " levelUpMoney=" + (leveledUp ? LEVEL_UP_MONEY_REWARD : 0)
                    + " moneyGain=" + moneyGain + " rubyGain=" + rubyGain + " ratingDelta=" + ratingDelta + " rating=" + pRating
                    + " medalGain=" + medalGain + " badge50=" + pReagentInv[REAGENT_WORMIX_BADGE]
                    + " materialReplay=" + bossAlreadyCompleted + " bonusReagent=" + bonusReagent
                    + " usedItemsDeducted=" + usedDeducted);
            saveProfile();
        }
    }

    /**
     * Списывает использованные в бою конечные заряды оружия (WeaponStructure: id, count).
     * Бесконечные (count == -1) и отсутствующие id не затрагиваются; остаток не уходит ниже нуля.
     * Возвращает количество изменённых позиций (для лога/сохранения).
     */
    private static int deductUsedItems(List<int[]> usedItems) {
        if (usedItems == null || usedItems.isEmpty()) {
            return 0;
        }
        int changed = 0;
        for (int[] it : usedItems) {
            if (it == null || it.length < 2) {
                continue;
            }
            int id = it[0];
            int used = it[1];
            if (used <= 0) {
                continue;
            }
            Integer curObj = pWeapons.get(Integer.valueOf(id));
            if (curObj == null) {
                continue;
            }
            int cur = curObj.intValue();
            if (cur <= 0) {
                // -1 — бесконечное оружие, 0 — уже пусто
                continue;
            }
            int now = Math.max(0, cur - used);
            if (now == 0) {
                pWeapons.remove(Integer.valueOf(id));
            } else {
                pWeapons.put(Integer.valueOf(id), Integer.valueOf(now));
            }
            changed++;
            log("     UsedItems: weapon " + id + " used=" + used + ": " + cur + " -> " + now);
        }
        return changed;
    }

    // Супербоссы: 4 ежедневных испытания (порядок совпадает с §_-P8§.§_-F2x§: easy, mid, hard, insane).
    // Каждое — комбинация двух обычных боссов (id из §_-k3§ / §_-3y§) и карта из §_-c14§.
    // Комбинации детерминированно меняются каждый день (сид = номер дня).
    private static final int[] SOLO_BOSS_IDS = {
            1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13,
            15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 27
    };
    private static final Map<Integer, Integer> BOSS_MAP = new HashMap<Integer, Integer>();
    static {
        // карты боссов из конструкторов сценариев (super(mapId) в §_-Ax§, §_-92T§, §_-U1B§)
        BOSS_MAP.put(1, 32);   // Farmer
        BOSS_MAP.put(2, 73);   // Hunter
        BOSS_MAP.put(3, 74);   // Maniacs
        BOSS_MAP.put(4, 28);   // Miner
        BOSS_MAP.put(5, 5);    // Samurai
        BOSS_MAP.put(6, 50);   // Sergeant
        BOSS_MAP.put(7, 40);   // Burning
        BOSS_MAP.put(8, 31);   // Wandering soul
        BOSS_MAP.put(9, 59);   // VoodooShaman
        BOSS_MAP.put(10, 60);  // Illusionist
        BOSS_MAP.put(11, 61);  // Vikings
        BOSS_MAP.put(12, 62);  // Pirate
        BOSS_MAP.put(13, 26);  // WindMaster
        BOSS_MAP.put(15, 64);
        BOSS_MAP.put(16, 66);
        BOSS_MAP.put(17, 65);
        BOSS_MAP.put(18, 67);
        BOSS_MAP.put(19, 70);
        BOSS_MAP.put(20, 75);
        BOSS_MAP.put(21, 87);
        BOSS_MAP.put(22, 96);
        BOSS_MAP.put(23, 94);
        BOSS_MAP.put(24, 99);
        BOSS_MAP.put(26, 101);
        BOSS_MAP.put(27, 85);
    }
    private static long heroicDayOverride = Long.MIN_VALUE;
    private static String lastHeroicLogKey = "";

    private static long currentHeroicDay() {
        if (heroicDayOverride != Long.MIN_VALUE) {
            return heroicDayOverride;
        }
        // номер дня по локальной дате (Java 8 LocalDate)
        return java.time.LocalDate.now().toEpochDay();
    }

    private static int[][] buildHeroicCombos(int progress, long day) {
        // Как в оригинале: ежедневные комбинации выбираются из ВСЕХ сюжетных боссов,
        // а доступность конкретной комбинации клиент проверяет сам:
        // оба босса должны быть пройдены в одиночку (bossId <= curSoloMissionId, §_-F2y§.§_-SK§).
        // Поэтому комбинация вида «Фермер + Фермер» доступна, если пройден Фермер.
        List<Integer> pool = new ArrayList<Integer>();
        for (int id : SOLO_BOSS_IDS) {
            pool.add(Integer.valueOf(id));
        }
        int n = pool.size();
        Random rnd = new Random(day * 2654435761L + 0x9E3779B97F4A7C15L);
        int[][] pairs = new int[4][2];
        int count = 0;
        int guard = 0;
        while (count < 4 && guard < 400) {
            guard++;
            int a = pool.get(rnd.nextInt(n)).intValue();
            int b = pool.get(rnd.nextInt(n)).intValue();
            int lo = Math.min(a, b);
            int hi = Math.max(a, b);
            boolean dup = false;
            for (int k = 0; k < count; k++) {
                if (pairs[k][0] == lo && pairs[k][1] == hi) {
                    dup = true;
                    break;
                }
            }
            if (dup) {
                continue;
            }
            pairs[count][0] = lo;
            pairs[count][1] = hi;
            count++;
        }
        // сортировка по сумме id боссов: easy (слабые) -> insane (сильные)
        for (int i = 0; i < pairs.length; i++) {
            for (int j = i + 1; j < pairs.length; j++) {
                if (pairs[j][0] + pairs[j][1] < pairs[i][0] + pairs[i][1]) {
                    int[] tmp = pairs[i];
                    pairs[i] = pairs[j];
                    pairs[j] = tmp;
                }
            }
        }
        return pairs;
    }

    private static int heroicMapFor(int[] pair) {
        Integer m = BOSS_MAP.get(Integer.valueOf(pair[0]));
        if (m == null) {
            m = BOSS_MAP.get(Integer.valueOf(pair[1]));
        }
        return m == null ? 32 : m.intValue();
    }

    private static String formatHeroic(int[][] combos, int[] maps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < combos.length; i++) {
            if (i > 0) {
                sb.append(" | ");
            }
            sb.append(combos[i][0]).append('+').append(combos[i][1]).append(" (map ").append(maps[i]).append(')');
        }
        return sb.toString();
    }

    private static byte[] buildArenaResultPayload() {
        try {
            long day = currentHeroicDay();
            int[][] combos = buildHeroicCombos(pCurSoloMissionId, day);
            int[] maps = new int[combos.length];
            for (int i = 0; i < combos.length; i++) {
                maps[i] = heroicMapFor(combos[i]);
            }
            if (gBound != null) {
                gBound.lastHeroicDay = day;
                gBound.lastHeroicSolo = pCurSoloMissionId;
                gBound.lastHeroicCombos = combos;
                gBound.lastHeroicMaps = maps;
            }
            String logKey = day + ":" + pCurSoloMissionId;
            if (!logKey.equals(lastHeroicLogKey)) {
                lastHeroicLogKey = logKey;
                log("     Heroic bosses (day " + day + ", soloProgress=" + pCurSoloMissionId + "): " + formatHeroic(combos, maps));
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeInt(5);                                  // battlesCount
            out.writeShort((short) pCurSoloMissionId);        // curSoloMissionId
            out.writeShort((short) pCurCooperativeMissionId); // curCooperativeMissionId
            out.writeByte(1);                                 // bossAvailable
            out.writeByte(1);                                 // superBossAvailable
            // heroicStructures: StructureVector<HeroicMissionStructure>
            // (ushort count; [short marker, ShortVector bossIds, uint mapId] *)
            out.writeShort(combos.length);
            for (int i = 0; i < combos.length; i++) {
                out.writeShort(1);                            // structure marker
                out.writeShort(2);                            // bossIds count (ShortVector)
                out.writeShort((short) combos[i][0]);
                out.writeShort((short) combos[i][1]);
                out.writeInt(maps[i]);                        // mapId
            }
            out.writeInt(0);                                  // delay
            out.writeInt(0);                                  // restoreBattlesDelay
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** GetFriendsForBoss (93) → GetFriendsForBossResult (1093): другие профили LAN (или напарник-заглушка). */
    private static byte[] handleGetFriendsForBoss(byte[] payload) {
        StringBuilder sb = new StringBuilder();
        try {
            if (payload.length >= 2) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
                int n = in.readUnsignedShort();
                for (int i = 0; i < n; i++) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(in.readShort());
                }
            }
        } catch (Exception e) {
            log("     GetFriendsForBoss parse warning: " + e + " raw=" + hexPreview(payload, 32));
        }
        try {
            ProfileData self = gBound != null ? gBound : gPrimary;
            List<ProfileData> friends = getFriendProfiles(self);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            // StructureArray<SimpleProfileStructure>
            out.writeShort(friends.size());
            for (ProfileData fr : friends) {
                out.writeShort(1);
                writeSimpleProfileStructure(out, fr);
            }
            // ShortVector states (0 = STATE_SUCCESS)
            out.writeShort(friends.size());
            for (int i = 0; i < friends.size(); i++) {
                out.writeShort(0);
            }
            out.flush();
            StringBuilder ids = new StringBuilder();
            for (ProfileData fr : friends) {
                if (ids.length() > 0) {
                    ids.append(',');
                }
                ids.append(fr.id).append(':').append(fr.name);
            }
            log("     GetFriendsForBoss: bossIds=[" + sb + "] -> friends=[" + ids + "]");
            return buildFrame(1093, baos.toByteArray(), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] buildGetRatingResultPayload(byte[] requestPayload) {
        try {
            int ratingType = 0;
            int battleWager = 0;
            if (requestPayload != null && requestPayload.length >= 4) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(requestPayload));
                ratingType = in.readShort();
                battleWager = in.readShort();
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeShort(1);          // userProfileStructures count
            out.writeShort(1);          // structure marker (ignored by reader)
            writeRatingProfileStructure(out);
            out.writeInt(pRating);      // rating
            out.writeInt(0);            // oldPlace
            out.writeInt(1);            // place
            out.writeShort((short) ratingType);
            out.writeShort((short) battleWager);
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void writeRatingProfileStructure(DataOutputStream out) throws IOException {
        out.writeInt(pId);          // id
        out.writeUTF(pName);        // name
        out.writeInt(pArmor);       // armor
        out.writeInt(pAttack);      // attack
        out.writeInt(pLevel);       // level
        out.writeInt(pMoney);       // money
        out.writeInt(pRealMoney);   // realMoney
        out.writeInt(pReaction);    // reactionRate
        out.writeInt(pRating);      // rating
        out.writeInt(1);            // groupCount
        out.writeShort((short) pHatId);
        out.writeShort((short) pRaceId);
        out.writeShort((short) pArtifactId);
        out.writeUTF("");           // socialOwnerIds
        // clanMember: marker 1 + пустая ClanMemberStructure
        out.writeShort(1);
        out.writeShort(0);          // rank
        out.writeInt(0);            // clanId
        out.writeUTF("");           // clanName
        out.writeShort(0);          // clanEmblem count
        out.writeInt(0);            // clanRating
        out.writeInt(0);            // clanSeasonRating
        out.writeShort(0);          // reviewState
        out.writeInt(0);            // prevSeasonTopPlace
        out.writeByte(0);           // rank
        out.writeByte(0);           // skin
        out.writeInt(activeVipExpiry(pVipExpiryTime)); // vipExpiryTime
        out.writeInt(Math.max(1, pRating)); // dailyRating (чтобы не отфильтровался в daily-рейтинге)
        out.writeInt(0);            // oldPlace
    }

    // ------------------------------------------------------------------
    // EnterAccount / UserProfileStructure
    // ------------------------------------------------------------------

    private static byte[] buildEnterAccountPayload() {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);

            // readStructure(UserProfileStructure): short marker 1 + structure
            out.writeShort(1);
            writeUserProfileStructure(out);

            // userProfileStructures: StructureArray<UserProfileStructure> — друзья/напарники (LAN)
            List<ProfileData> friends = getFriendProfiles(gBound != null ? gBound : gPrimary);
            out.writeShort(friends.size());
            for (ProfileData fr : friends) {
                out.writeShort(1);
                writeUserProfileStructureData(out, fr, socialIdsFor(fr));
            }
            // loginAwards: StructureArray<LoginAwardStructure>
            out.writeShort(0);

            out.writeShort(friends.size()); // onlineFriends
            out.writeShort(friends.size()); // friends
            out.writeUTF(pSessionKey);      // sessionKey
            out.writeByte(3);               // availableSearchKeys
            // reagents: IntVector, индекс = id реагента (см. UserProfile.initReagentBackpack / §_-mr§.§_-O1h§)
            int reagentVecLen = Math.max(51, GameCatalog.maxReagentId + 1);
            out.writeShort(reagentVecLen);
            for (int i = 0; i < reagentVecLen; i++) {
                int count = (i < pReagentInv.length) ? pReagentInv[i] : 0;
                out.writeInt(Math.max(0, count));
            }
            out.writeShort((short) pCurSoloMissionId);       // curSoloMissionId
            out.writeShort((short) pCurCooperativeMissionId); // curCooperativeMissionId
            out.writeShort(0);              // invites (ignored short)
            out.writeByte((byte) (pRenameActs & 0x7F)); // renameAct (число бесплатных смен ника)
            out.writeInt((int) (System.currentTimeMillis() / 1000L)); // serverTime
            out.writeShort(0);              // backpackConfig1 ShortArray
            out.writeShort(0);              // backpackConfig2
            out.writeShort(0);              // backpackConfig3
            out.writeByte(0);               // activeBackpackConfig
            out.writeShort(0);              // hotkeys ShortArray
            out.writeByte(0);               // loginSequence
            out.writeShort(0);              // races
            out.writeInt(0);                // selectRaceTime
            refreshDeposits();
            out.writeShort(pDeposits.size()); // depositStructures StructureArray
            for (DepositData dep : pDeposits) {
                out.writeShort(1);          // structure marker
                writeDepositStructure(out, dep);
            }
            out.writeShort(0);              // skins ByteArray
            out.writeInt(0);                // lastPaymentTime = 0 (chat unavailable)
            out.writeShort(0);              // restrictions StructureArray
            out.writeShort(0);              // cookies count (ushort)
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static List<Integer> parseIntList(String csv) {
        List<Integer> list = new ArrayList<Integer>();
        if (csv == null || csv.trim().length() == 0) {
            return list;
        }
        String[] parts = csv.split(",");
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i].trim();
            if (s.length() == 0) {
                continue;
            }
            try {
                list.add(Integer.valueOf(Integer.parseInt(s)));
            } catch (Exception ignored) {
            }
        }
        return list;
    }

    private static String formatIntList(Collection<Integer> list) {
        StringBuilder sb = new StringBuilder();
        for (Integer v : list) {
            if (v == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(v.intValue());
        }
        return sb.toString();
    }

    private static void parseMapInto(String csv, Map<Integer, Integer> out) {
        if (csv == null || csv.trim().length() == 0) {
            return;
        }
        String[] parts = csv.split(",");
        for (int i = 0; i < parts.length; i++) {
            String s = parts[i].trim();
            int colon = s.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                int k = Integer.parseInt(s.substring(0, colon).trim());
                int v = Integer.parseInt(s.substring(colon + 1).trim());
                out.put(Integer.valueOf(k), Integer.valueOf(v));
            } catch (Exception ignored) {
            }
        }
    }

    private static String formatIntMap(Map<Integer, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : map.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(e.getKey().intValue()).append(':').append(e.getValue().intValue());
        }
        return sb.toString();
    }

    private static String formatReagentInv() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pReagentInv.length; i++) {
            if (pReagentInv[i] > 0) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(i).append(':').append(pReagentInv[i]);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Друзья/напарники LAN
    // ------------------------------------------------------------------

    private static final int SYNTHETIC_PARTNER_ID = 19999;

    private static String socialIdsFor(ProfileData d) {
        String sid = (d.loginId != null && d.loginId.length() > 0) ? d.loginId : ("player" + d.id);
        return "11#" + sid; // 11 = SocialType.MOBILE_ANDROID.servercode
    }

    private static ProfileData makeSyntheticPartner(ProfileData self) {
        ProfileData d = new ProfileData();
        d.id = SYNTHETIC_PARTNER_ID;
        d.name = "Напарник";
        d.loginId = "partner";
        d.sessionKey = "";
        d.level = self != null ? Math.max(1, Math.min(MAX_LEVEL, self.level)) : 1;
        d.rating = self != null ? self.rating : 0;
        d.money = 0;
        d.realMoney = 0;
        d.armor = self != null ? self.armor : 0;
        d.attack = self != null ? self.attack : 0;
        d.hatId = HAT_FARMER;
        d.artifactId = ARTIFACT_WOODEN_SHIELD;
        d.raceId = RACE_BOXER;
        d.weapons.put(Integer.valueOf(WEAPON_BAZOOKA), Integer.valueOf(-1));
        d.stuff.add(Integer.valueOf(HAT_FARMER));
        d.stuff.add(Integer.valueOf(ARTIFACT_WOODEN_SHIELD));
        d.reagentInv = new int[(self != null && self.reagentInv != null) ? self.reagentInv.length : Math.max(64, GameCatalog.maxReagentId + 1)];
        return d;
    }

    private static List<ProfileData> getFriendProfiles(ProfileData self) {
        List<ProfileData> res = new ArrayList<ProfileData>();
        for (ProfileData d : gProfiles) {
            if (d != self) {
                res.add(d);
            }
        }
        if (res.isEmpty()) {
            res.add(makeSyntheticPartner(self));
        }
        return res;
    }

    private static byte[] buildFriendListPageResultPayload() {
        try {
            ProfileData self = gBound != null ? gBound : gPrimary;
            List<ProfileData> friends = getFriendProfiles(self);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            // StructureArray<UserProfileStructure>: ushort count; [short marker + structure]*
            out.writeShort(friends.size());
            for (ProfileData fr : friends) {
                out.writeShort(1);
                writeUserProfileStructureData(out, fr, socialIdsFor(fr));
            }
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void writeUserProfileStructureData(DataOutputStream out, ProfileData d, String socialIds) throws IOException {
        writeUserProfileStructureData(out, d, socialIds, false);
    }

    private static void writeUserProfileStructureData(DataOutputStream out, ProfileData d, String socialIds,
                                                      boolean soloBossBalance) throws IOException {
        out.writeInt(d.id);
        out.writeInt(d.money);
        out.writeInt(d.realMoney);
        out.writeInt(d.rating);

        int validTeam = 0;
        for (TeamMember tm : d.team) {
            if (GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                validTeam++;
            }
        }
        out.writeShort(1 + validTeam);
        int playerArmor = soloBossBalance ? buffSoloBossStat(d.armor, SOLO_BOSS_ARMOR_MULT) : d.armor;
        int playerAttack = soloBossBalance ? buffSoloBossStat(d.attack, SOLO_BOSS_ATTACK_MULT) : d.attack;
        writeWormEntry(out, d.id, playerArmor, playerAttack, d.level, d.experience, d.hatId, d.raceId,
                d.artifactId, d.name, 0, true);
        for (TeamMember tm : d.team) {
            GameCatalog.Merc merc = GameCatalog.mercs.get(Integer.valueOf(tm.id));
            if (merc == null) {
                continue;
            }
            int mercArmor = soloBossBalance ? buffSoloBossStat(merc.armor, SOLO_BOSS_ARMOR_MULT) : merc.armor;
            int mercAttack = soloBossBalance ? buffSoloBossStat(merc.attack, SOLO_BOSS_ATTACK_MULT) : merc.attack;
            writeWormEntry(out, merc.id, mercArmor, mercAttack, merc.level, 0,
                    teamHatId(tm, merc), merc.race, teamArtifactId(tm, merc), merc.name, tm.type, tm.active);
        }

        int weaponsCount = 0;
        for (Map.Entry<Integer, Integer> e : d.weapons.entrySet()) {
            if (e.getValue() != null && e.getValue().intValue() != 0) {
                weaponsCount++;
            }
        }
        out.writeShort(weaponsCount);
        for (Map.Entry<Integer, Integer> e : d.weapons.entrySet()) {
            if (e.getValue() != null && e.getValue().intValue() != 0) {
                out.writeShort((short) e.getKey().intValue());
                out.writeShort((short) e.getValue().intValue());
            }
        }

        LinkedHashSet<Integer> allStuff = new LinkedHashSet<Integer>();
        for (Integer sid : d.stuff) {
            if (sid != null && sid.intValue() > 0) {
                allStuff.add(sid);
            }
        }
        if (d.hatId > 0) {
            allStuff.add(Integer.valueOf(d.hatId));
        }
        if (d.artifactId > 0) {
            allStuff.add(Integer.valueOf(d.artifactId));
        }
        out.writeShort(allStuff.size());
        for (Integer sid : allStuff) {
            out.writeShort((short) sid.intValue());
        }

        out.writeShort(0);          // temporalStuff
        out.writeInt(d.reaction);   // reactionRate
        out.writeUTF(socialIds == null ? "" : socialIds); // socialIds
        out.writeShort(d.recipes.size());
        for (int i = 0; i < d.recipes.size(); i++) {
            out.writeShort((short) d.recipes.get(i).intValue());
        }

        // clanMember: marker 1 + пустая структура
        out.writeShort(1);
        out.writeShort(0);
        out.writeInt(0);
        out.writeUTF("");
        out.writeShort(0);
        out.writeInt(0);
        out.writeInt(0);
        out.writeShort(0);
        out.writeInt(0);

        out.writeByte(0);           // extraGroupSlotsCount

        // rentedItems: marker 1 + структура (VIP activeUntil + все оружие на время VIP)
        out.writeShort(1);
        writeRentedItemsStructureData(out, d.vipExpiryTime);

        out.writeInt(0);            // rankPoints
        out.writeByte(0);           // bestRank
    }

    private static void writeSimpleProfileStructure(DataOutputStream out, ProfileData d) throws IOException {
        out.writeInt(d.id);
        out.writeUTF(d.name == null ? "Player" : d.name);
        out.writeInt(d.armor);
        out.writeInt(d.attack);
        out.writeInt(d.level);
        out.writeInt(d.money);
        out.writeInt(d.realMoney);
        out.writeInt(d.reaction);
        out.writeInt(d.rating);
        // groupCount — количество бойцов в отряде (игрок + наёмники)
        int groupCount = 1;
        for (TeamMember tm : d.team) {
            if (GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                groupCount++;
            }
        }
        out.writeInt(groupCount);
        out.writeShort((short) d.hatId);
        out.writeShort((short) d.raceId);
        out.writeShort((short) d.artifactId);
        out.writeUTF(socialIdsFor(d));
        out.writeShort(0);          // clanMember: marker 0 (null)
        out.writeByte(0);           // rank
        out.writeByte(0);           // skin
        out.writeInt(activeVipExpiry(d.vipExpiryTime)); // vipExpiryTime
    }

    private static void writeUserProfileStructure(DataOutputStream out) throws IOException {
        out.writeInt(pId);          // id (uint)
        out.writeInt(pMoney);       // money
        out.writeInt(pRealMoney);   // realMoney
        out.writeInt(pRating);      // rating

        // wormsGroup: StructureArray<WormStructure> — игрок + нанятые в команду боты
        int validTeam = 0;
        for (TeamMember tm : pTeam) {
            if (GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                validTeam++;
            }
        }
        out.writeShort(1 + validTeam); // count
        writeWormEntry(out, pId, pArmor, pAttack, pLevel, pExperience, pHatId, pRaceId,
                pArtifactId, pName, 0, true);
        for (TeamMember tm : pTeam) {
            GameCatalog.Merc merc = GameCatalog.mercs.get(Integer.valueOf(tm.id));
            if (merc == null) {
                continue;
            }
            writeWormEntry(out, merc.id, merc.armor, merc.attack, merc.level, 0,
                    teamHatId(tm, merc), merc.race, teamArtifactId(tm, merc), merc.name, tm.type, tm.active);
        }

        // weaponRecordList: short count; per item short id + short count
        int weaponsCount = 0;
        for (Map.Entry<Integer, Integer> e : pWeapons.entrySet()) {
            if (e.getValue() != null && e.getValue().intValue() != 0) {
                weaponsCount++;
            }
        }
        out.writeShort(weaponsCount);
        for (Map.Entry<Integer, Integer> e : pWeapons.entrySet()) {
            if (e.getValue() != null && e.getValue().intValue() != 0) {
                out.writeShort((short) e.getKey().intValue());
                out.writeShort((short) e.getValue().intValue());
            }
        }

        // stuff ShortArray: все купленные/крафтовые шапки и артефакты
        LinkedHashSet<Integer> allStuff = new LinkedHashSet<Integer>();
        for (Integer sid : pStuff) {
            if (sid != null && sid.intValue() > 0) {
                allStuff.add(sid);
            }
        }
        if (pHatId > 0) {
            allStuff.add(Integer.valueOf(pHatId));
        }
        if (pArtifactId > 0) {
            allStuff.add(Integer.valueOf(pArtifactId));
        }
        out.writeShort(allStuff.size());
        for (Integer sid : allStuff) {
            out.writeShort((short) sid.intValue());
        }

        // temporalStuff: ushort field, empty
        out.writeShort(0);
        out.writeInt(pReaction);    // reactionRate
        out.writeUTF("");           // socialIds
        // recipes ShortArray: id рецептов улучшения оружия (клиент восстанавливает дерево улучшений)
        out.writeShort(pRecipes.size());
        for (int i = 0; i < pRecipes.size(); i++) {
            out.writeShort((short) pRecipes.get(i).intValue());
        }

        // clanMember: marker 1 + пустая структура (чтобы не было null)
        out.writeShort(1);
        out.writeShort(0);          // rank
        out.writeInt(0);            // clanId
        out.writeUTF("");           // clanName
        out.writeShort(0);          // clanEmblem count (ushort)
        out.writeInt(0);            // clanRating
        out.writeInt(0);            // clanSeasonRating
        out.writeShort(0);          // reviewState
        out.writeInt(0);            // prevSeasonTopPlace

        out.writeByte(0);           // extraGroupSlotsCount

        // rentedItems: marker 1 + структура (UserProfile.initFromStructure не проверяет null!)
        out.writeShort(1);
        writeRentedItemsStructureData(out, pVipExpiryTime);

        out.writeInt(0);            // rankPoints
        out.writeByte(0);           // bestRank
    }

    private static void writeWormEntry(DataOutputStream out, int ownerId, int armor, int attack, int level,
                                       int experience, int hatId, int raceId, int artifactId,
                                       String name, int teamMemberType, boolean isActive) throws IOException {
        out.writeShort(1);              // structure marker (ignored by reader)
        out.writeInt(ownerId);          // ownerId
        out.writeByte((byte) armor);    // armor
        out.writeByte((byte) attack);   // attack
        out.writeByte((byte) level);    // level
        out.writeInt(experience);       // experience
        out.writeShort((short) hatId);  // hatId
        out.writeByte((byte) raceId);   // raceId
        out.writeByte(0);               // skin
        out.writeShort((short) artifactId); // artifactId
        out.writeUTF("");               // socialOwnerIds
        out.writeUTF(name == null ? "" : name); // name
        out.writeShort((short) teamMemberType); // teamMemberType (0 — игрок, 4 — бот §_-9p§)
        out.writeByte(isActive ? 1 : 0); // isActive
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static void initDefaultProfileIfNeeded() {
        pWeapons.clear();
        pWeapons.put(Integer.valueOf(WEAPON_BAZOOKA), Integer.valueOf(-1));
        pStuff.clear();
        pStuff.add(Integer.valueOf(HAT_FARMER));
        pStuff.add(Integer.valueOf(ARTIFACT_WOODEN_SHIELD));
    }

    // Атомарная запись профиля (важно для Android): tmp -> fsync -> rename, старая версия в .bak.
    private static void writePropertiesAtomically(Properties p, String path, String comment) throws IOException {
        File target = new File(path);
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File tmp = new File(parent, target.getName() + ".tmp");
        File bak = new File(parent, target.getName() + ".bak");
        FileOutputStream out = new FileOutputStream(tmp, false);
        try {
            p.store(out, comment);
            out.flush();
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (target.exists()) {
            if (bak.exists()) {
                bak.delete();
            }
            if (!target.renameTo(bak)) {
                // не смогли сделать бэкап — просто перезапишем target ниже
            }
        }
        if (!tmp.renameTo(target)) {
            // запасной вариант, если rename не сработал (например, из-за особенностей ФС)
            FileOutputStream out2 = new FileOutputStream(target, false);
            try {
                p.store(out2, comment);
                out2.flush();
                out2.getFD().sync();
            } finally {
                out2.close();
            }
            tmp.delete();
        }
    }

    private static void loadProfile() {
        java.io.File f = new java.io.File(profilePath);
        if (!f.isFile()) {
            File bak = new File(profilePath + ".bak");
            if (bak.isFile()) {
                log("Profile file missing, loading backup " + bak.getPath());
                f = bak;
            } else {
                applyLanTestOverrides();
                log("Profile file not found, using defaults");
                return;
            }
        }
        try {
            Properties p = new Properties();
            FileInputStream in = new FileInputStream(f);
            try {
                p.load(in);
            } finally {
                in.close();
            }
            pId = parseInt(p.getProperty("id"), PROFILE_ID);
            pMoney = parseInt(p.getProperty("money"), pMoney);
            pRealMoney = parseInt(p.getProperty("realMoney"), pRealMoney);
            pRating = parseInt(p.getProperty("rating"), pRating);
            pLevel = parseInt(p.getProperty("level"), pLevel);
            pExperience = parseInt(p.getProperty("experience"), pExperience);
            pCurSoloMissionId = parseInt(p.getProperty("curSoloMissionId"), pCurSoloMissionId);
            pCurCooperativeMissionId = parseInt(p.getProperty("curCooperativeMissionId"), pCurCooperativeMissionId);
            pHatId = parseInt(p.getProperty("hatId"), pHatId);
            pArtifactId = parseInt(p.getProperty("artifactId"), pArtifactId);
            pRaceId = parseInt(p.getProperty("raceId"), pRaceId);
            pArmor = parseInt(p.getProperty("armor"), pArmor);
            pAttack = parseInt(p.getProperty("attack"), pAttack);
            pReaction = Math.max(0, parseInt(p.getProperty("reaction"), pReaction));
            pRenameActs = Math.max(0, Math.min(127, parseInt(p.getProperty("renameActs"), pRenameActs)));
            pVipExpiryTime = parseInt(p.getProperty("vipExpiryTime"), pVipExpiryTime);
            if (pVipExpiryTime < 0) {
                pVipExpiryTime = 0;
            }
            parseDepositsInto(p.getProperty("deposits", ""), pDeposits);
            pLastRatingAwardDay = parseLong(p.getProperty("lastRatingAwardDay"), pLastRatingAwardDay);
            pLoginId = p.getProperty("loginId", pLoginId == null ? "" : pLoginId);
            pSessionKey = p.getProperty("sessionKey", pSessionKey);
            pName = p.getProperty("name", pName);
            if (pHatId < 0) {
                pHatId = 0;
            }
            if (pArtifactId < 0) {
                pArtifactId = 0;
            }

            // Оружие
            pWeapons.clear();
            if (p.containsKey("weapons")) {
                parseMapInto(p.getProperty("weapons", ""), pWeapons);
            } else {
                int wid = parseInt(p.getProperty("weaponId"), WEAPON_BAZOOKA);
                int wcnt = parseInt(p.getProperty("weaponCount"), -1);
                if (wcnt != 0) {
                    pWeapons.put(Integer.valueOf(wid), Integer.valueOf(wcnt));
                }
                log("Migrated legacy weaponId=" + wid + " weaponCount=" + wcnt + " -> weapons=" + formatIntMap(pWeapons));
            }
            // Рецепты улучшений
            pRecipes.clear();
            pRecipes.addAll(parseIntList(p.getProperty("recipes", "")));
            // Шапки/артефакты
            pStuff.clear();
            if (p.containsKey("stuff")) {
                pStuff.addAll(parseIntList(p.getProperty("stuff", "")));
            } else {
                if (pHatId > 0) {
                    pStuff.add(Integer.valueOf(pHatId));
                }
                if (pArtifactId > 0) {
                    pStuff.add(Integer.valueOf(pArtifactId));
                }
                log("Migrated legacy hatId=" + pHatId + " artifactId=" + pArtifactId + " -> stuff=" + pStuff);
            }
            if (pHatId > 0) {
                pStuff.add(Integer.valueOf(pHatId));
            }
            if (pArtifactId > 0) {
                pStuff.add(Integer.valueOf(pArtifactId));
            }
            // Реагенты
            pReagentInv = new int[Math.max(64, GameCatalog.maxReagentId + 1)];
            if (p.containsKey("reagentInv")) {
                Map<Integer, Integer> rmap = new LinkedHashMap<Integer, Integer>();
                parseMapInto(p.getProperty("reagentInv", ""), rmap);
                for (Map.Entry<Integer, Integer> e : rmap.entrySet()) {
                    int id = e.getKey().intValue();
                    if (id >= 0 && id < pReagentInv.length) {
                        pReagentInv[id] = Math.max(0, e.getValue().intValue());
                    }
                }
            } else {
                // Старый формат: reagents=id,id,... (собранные реагенты без количеств)
                for (Integer rid : parseIntList(p.getProperty("reagents", ""))) {
                    int id = rid.intValue();
                    if (id >= 0 && id < pReagentInv.length) {
                        pReagentInv[id]++;
                    }
                }
                log("Migrated legacy reagents csv -> reagentInv=" + formatReagentInv());
            }
            // Достижения
            pAchValues.clear();
            parseMapInto(p.getProperty("achValues", ""), pAchValues);
            pAchBools.clear();
            pAchBools.addAll(parseIntList(p.getProperty("achBools", "")));
            pInvestedAwardPoints = parseInt(p.getProperty("investedAwardPoints"), 0);
            if (pInvestedAwardPoints < 0) {
                pInvestedAwardPoints = 0;
            }
            // Команда (наёмники)
            pTeam.clear();
            parseTeamInto(p.getProperty("team", ""), pTeam);
            applyLanTestOverrides();
            log("Profile loaded from " + profilePath + ": weapons=" + formatIntMap(pWeapons)
                    + " recipes=" + pRecipes + " stuff=" + pStuff + " reagents=" + formatReagentInv()
                    + " achValues=" + formatIntMap(pAchValues) + " achBools=" + pAchBools
                    + " invested=" + pInvestedAwardPoints);
        } catch (Exception e) {
            log("Profile load error: " + e + "; using defaults");
        }
    }

    private static int parseInt(String s, int def) {
        if (s == null) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static long parseLong(String s, long def) {
        if (s == null) {
            return def;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static void saveProfile() {
        synchronized (STATE_LOCK) {
            try {
                Properties p = new Properties();
                p.setProperty("id", String.valueOf(pId));
                p.setProperty("money", String.valueOf(pMoney));
                p.setProperty("realMoney", String.valueOf(pRealMoney));
                p.setProperty("rating", String.valueOf(pRating));
                p.setProperty("level", String.valueOf(pLevel));
                p.setProperty("experience", String.valueOf(pExperience));
                p.setProperty("curSoloMissionId", String.valueOf(pCurSoloMissionId));
                p.setProperty("curCooperativeMissionId", String.valueOf(pCurCooperativeMissionId));
                p.setProperty("hatId", String.valueOf(pHatId));
                p.setProperty("artifactId", String.valueOf(pArtifactId));
                p.setProperty("raceId", String.valueOf(pRaceId));
                p.setProperty("armor", String.valueOf(pArmor));
                p.setProperty("attack", String.valueOf(pAttack));
                p.setProperty("reaction", String.valueOf(pReaction));
                p.setProperty("renameActs", String.valueOf(pRenameActs));
                p.setProperty("vipExpiryTime", String.valueOf(pVipExpiryTime));
                p.setProperty("deposits", formatDeposits());
                p.setProperty("lastRatingAwardDay", String.valueOf(pLastRatingAwardDay));
                p.setProperty("loginId", pLoginId == null ? "" : pLoginId);
                p.setProperty("sessionKey", pSessionKey == null ? SESSION_KEY : pSessionKey);
                p.setProperty("name", pName == null ? "Player" : pName);
                p.setProperty("weapons", formatIntMap(pWeapons));
                p.setProperty("recipes", formatIntList(pRecipes));
                p.setProperty("stuff", formatIntList(pStuff));
                p.setProperty("reagentInv", formatReagentInv());
                p.setProperty("achValues", formatIntMap(pAchValues));
                p.setProperty("achBools", formatIntList(pAchBools));
                p.setProperty("investedAwardPoints", String.valueOf(pInvestedAwardPoints));
                p.setProperty("team", formatTeam());
                writePropertiesAtomically(p, profilePath, "Wormix OfflineServer local profile");
                log("Profile saved: soloMissionId=" + pCurSoloMissionId + " level=" + pLevel
                        + " exp=" + pExperience + " money=" + pMoney + " realMoney=" + pRealMoney + " rating=" + pRating
                        + " weapons=" + formatIntMap(pWeapons) + " recipes=" + pRecipes
                        + " stuff=" + pStuff + " hat=" + pHatId + " artifact=" + pArtifactId
                        + " reagents=" + formatReagentInv() + " achValues=" + pAchValues.size()
                        + " achBools=" + pAchBools.size() + " invested=" + pInvestedAwardPoints
                        + " vipExpiry=" + pVipExpiryTime + " deposits=[" + formatDeposits() + "]"
                        + " team=[" + formatTeam() + "]");
            } catch (Exception e) {
                log("Profile save error: " + e);
            }
        }
    }

    private static String hexPreview(byte[] data, int max) {
        if (data == null || data.length == 0) {
            return "(empty)";
        }
        int n = Math.min(data.length, max);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", data[i] & 0xFF));
        }
        if (data.length > n) {
            sb.append(" ...");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // PvP / LAN co-op (TCP-сокет): супербоссы и «боссы с другом»
    // ------------------------------------------------------------------

    private static final int PVP_BATTLE_TYPE_PVE_FRIEND = 1;
    private static final int PVP_BATTLE_TYPE_PVE_PARTNER = 2;

    private static final class PvpConn {
        Socket socket;
        DataInputStream in;
        OutputStream out;
        String peer = "";
        String peerIp = "";
        ProfileData profile;
        PvpBattle battle;
        int playerNum = -1;
        volatile boolean closed = false;
        final Object sendLock = new Object();

        void send(int id, byte[] payload, boolean md5) {
            if (closed || out == null) {
                return;
            }
            try {
                byte[] frame = buildFrame(id, payload, md5);
                synchronized (sendLock) {
                    out.write(frame);
                    out.flush();
                }
            } catch (IOException e) {
                closeQuietly();
            }
        }

        void closeQuietly() {
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static final class PvpBattle {
        int battleId;
        int battleType;
        int mapId;
        int wagerId;
        int questId;
        int seed;
        int[] missionIds = new int[0];
        byte[] reagentsForBattle = new byte[0];
        final List<ProfileData> players = new ArrayList<ProfileData>();
        final List<PvpConn> conns = new ArrayList<PvpConn>();
        final List<Integer> teamNums = new ArrayList<Integer>(); // команда каждого игрока (0/1; для PvE все 0)
        boolean[] ready = new boolean[0];
        boolean[] surrender = new boolean[0];
        boolean[] rewardsApplied = new boolean[0];
        int currentTurn = 1;
        final Set<Integer> endedThisTurn = new HashSet<Integer>();
        final Set<Integer> deadSquads = new HashSet<Integer>();
        int humanSquads = 1;
        int heroicIndex = -1;
        int forcedWinnerTeam = -1; // при сдаче в PvP-бое
        boolean started = false;
        long createdMillis = System.currentTimeMillis();
    }

    private static final Map<Integer, PvpBattle> gPvpBattles = new HashMap<Integer, PvpBattle>();
    private static int gNextPvpBattleId = 5000;
    // Очередь «Случайного напарника» (PVE_PARTNER): два игрока на одного босса соединяются в один бой.
    private static final List<PvpBattle> gPvpPartnerQueue = new ArrayList<PvpBattle>();
    private static final long PVP_PARTNER_WAIT_MS = 3000L;
    // Очередь ранговых PvP-боёв (ставки): дуэль 1v1 (battleType 4) и 2x2 (battleType 6).
    private static final List<PvpBattle> gPvpWagerQueue = new ArrayList<PvpBattle>();
    private static final int PVP_RATING_WIN = 10;
    private static final int PVP_RATING_LOSE = -5;
    // Ставки (§_-aF§ / §_-61o§): id -> {ставка (bet), выигрыш (prize), опыт (exp)}
    private static final int[][] PVP_WAGERS = {
            {1, 15, 12, 3},    // WAGER_1: Дуэль 15
            {2, 50, 40, 6},    // WAGER_2: Дуэль 50
            {3, 300, 240, 2},  // WAGER_3: Дуэль 300
            {4, 50, 40, 4},    // WAGER_4: 2x2 (с другом)
            {6, 50, 120, 2},   // WAGER_6: Выживание
            {7, 50, 40, 4}     // WAGER_7: 2x2 (случайный)
    };

    private static int[] pvpWagerInfo(int wagerId) {
        for (int[] w : PVP_WAGERS) {
            if (w[0] == wagerId) {
                return w;
            }
        }
        return null;
    }

    // --lan-test: тестовый режим для LAN (все боссы доступны сразу, без прокачки).
    private static boolean lanTestMode = false;

    private static void applyLanTestOverrides() {
        if (!lanTestMode) {
            return;
        }
        pLevel = Math.max(pLevel, MAX_LEVEL);
        pCurSoloMissionId = Math.max(pCurSoloMissionId, 27);       // все одиночные боссы пройдены -> доступны для повтора
        pCurCooperativeMissionId = Math.max(pCurCooperativeMissionId, 104); // кооп-боссы 101..104 пройдены, 105 доступен
    }

    // Награды супербоссов по сложности (§_-P8§): {exp, money, ruby, badge}
    private static final int[][] HEROIC_REWARDS = {
            {100, 50, 0, 2},
            {130, 65, 0, 3},
            {160, 80, 0, 4},
            {200, 100, 0, 5}
    };
    // Оружие за супербоссов: пары id,count (BANDAGE=72, ANTITOXIN=80)
    private static final int[][] HEROIC_WEAPONS = {
            {72, 2, 80, 2},
            {72, 2, 80, 2},
            {72, 3, 80, 3},
            {72, 4, 80, 4}
    };
    // Кооп-боссы (§_-02V§, id 101..105): {exp, money, ruby, badge, hatId, weaponId,count...}
    private static final int[][] COOP_REGULAR_REWARDS = {
            {30, 80, 0, 0, 1068, 24, 1, 58, 1},            // 101 Paladin
            {30, 80, 0, 0, 1069, 64, 1, 107, 1},           // 102 Hacker
            {40, 90, 0, 0, 1072, 72, 2, 24, 2, 26, 2},     // 103 Thieves
            {40, 90, 0, 0, 1076, 80, 2, 65, 2, 28, 1},     // 104 Psionics
            {50, 100, 0, 0, 1073, 72, 2, 75, 1, 36, 1}     // 105 Phantoms
    };
    private static final int[][] COOP_FIRST_REWARDS = {
            {60, 0, 1, 0, 1068, 24, 2, 58, 2},
            {60, 0, 1, 0, 1069, 64, 2, 107, 2},
            {80, 0, 2, 0, 1072, 72, 4, 24, 3, 26, 3},
            {80, 0, 2, 0, 1076, 80, 4, 65, 3, 28, 2},
            {100, 0, 2, 0, 1073, 72, 4, 75, 2, 36, 2}
    };

    private static void startPolicyServer(final int policyPort) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ServerSocket ss = new ServerSocket();
                    ss.setReuseAddress(true);
                    ss.bind(new InetSocketAddress("0.0.0.0", policyPort));
                    gPolicyServerSocket = ss;
                    log("Flash policy server listening on 0.0.0.0:" + policyPort);
                    while (!gShuttingDown) {
                        final Socket s;
                        try {
                            s = ss.accept();
                        } catch (IOException e) {
                            if (gShuttingDown) {
                                break;
                            }
                            throw e;
                        }
                        Thread wt = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    s.setSoTimeout(3000);
                                    InputStream in = s.getInputStream();
                                    byte[] buf = new byte[256];
                                    in.read(buf);
                                    String resp = "<?xml version=\"1.0\"?><cross-domain-policy><allow-access-from domain=\"*\" to-ports=\"*\" /></cross-domain-policy>\u0000";
                                    OutputStream os = s.getOutputStream();
                                    os.write(resp.getBytes(StandardCharsets.ISO_8859_1));
                                    os.flush();
                                } catch (Exception ignored) {
                                } finally {
                                    try {
                                        s.close();
                                    } catch (IOException ignored) {
                                    }
                                }
                            }
                        }, "wormix-policy-client");
                        wt.setDaemon(true);
                        wt.start();
                    }
                } catch (Exception e) {
                    if (!gShuttingDown) {
                        log("Policy server not started on " + policyPort + ": " + e);
                    }
                }
            }
        }, "wormix-policy");
        t.setDaemon(true);
        t.start();
    }

    private static void startPvpListener(final int pvpPort) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ServerSocket ss = new ServerSocket();
                    ss.setReuseAddress(true);
                    ss.bind(new InetSocketAddress("0.0.0.0", pvpPort));
                    gPvpServerSocket = ss;
                    log("PvP/co-op socket listening on 0.0.0.0:" + pvpPort);
                    while (!gShuttingDown) {
                        final Socket s;
                        try {
                            s = ss.accept();
                        } catch (IOException e) {
                            if (gShuttingDown) {
                                break;
                            }
                            throw e;
                        }
                        Thread ct = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    s.setSoTimeout(0);
                                    BufferedInputStream in = new BufferedInputStream(s.getInputStream());
                                    handlePvpSocket(s, in, String.valueOf(s.getRemoteSocketAddress()));
                                } catch (Exception e) {
                                    log("PVP " + s.getRemoteSocketAddress() + " error: " + e);
                                    try {
                                        s.close();
                                    } catch (IOException ignored) {
                                    }
                                }
                            }
                        }, "wormix-pvp-client");
                        ct.setDaemon(true);
                        ct.start();
                    }
                } catch (Exception e) {
                    if (!gShuttingDown) {
                        log("PvP listener not started on " + pvpPort + ": " + e);
                    }
                }
            }
        }, "wormix-pvp-listener");
        t.setDaemon(true);
        t.start();
    }

    private static boolean readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) {
                return false;
            }
            off += n;
        }
        return true;
    }

    private static void handlePvpSocket(Socket socket, BufferedInputStream in, String peer) throws IOException {
        PvpConn conn = new PvpConn();
        conn.socket = socket;
        conn.in = new DataInputStream(in);
        conn.out = socket.getOutputStream();
        conn.peer = peer;
        conn.peerIp = socket.getInetAddress() != null ? socket.getInetAddress().getHostAddress() : "";
        log("PVP " + peer + " connected");
        try {
            while (!conn.closed) {
                byte[] hdr = new byte[7];
                if (!readFully(conn.in, hdr)) {
                    break;
                }
                int flags = hdr[0] & 0xFF;
                int cmdField = ((hdr[1] & 0xFF) << 8) | (hdr[2] & 0xFF);
                long lenField = ((long) (hdr[3] & 0xFF) << 24) | ((long) (hdr[4] & 0xFF) << 16)
                        | ((long) (hdr[5] & 0xFF) << 8) | (long) (hdr[6] & 0xFF);
                int id = cmdField & 0x7FFF;
                int len = (int) (lenField & 0x3FFFFFFFL);
                if (len < 0 || len > 4 * 1024 * 1024) {
                    log("PVP " + peer + " bad frame id=" + id + " len=" + len + " flags=0x" + Integer.toHexString(flags));
                    break;
                }
                byte[] payload = new byte[len];
                if (!readFully(conn.in, payload)) {
                    break;
                }
                handlePvpFrame(conn, id, payload);
            }
        } catch (IOException e) {
            if (!conn.closed) {
                log("PVP " + peer + " IO: " + e);
            }
        } finally {
            conn.closeQuietly();
            onPvpDisconnect(conn);
        }
    }

    private static void handlePvpFrame(final PvpConn conn, final int id, final byte[] payload) {
        if (id != 16 && id != 1007 && id != 1014 && id != 1017) {
            log("PVP " + conn.peer + " <- id=" + id + " (" + cmdName(id) + ") len=" + payload.length
                    + " " + hexPreview(payload, 40));
        }
        try {
            switch (id) {
                case 16: // Ping
                    conn.send(10017, new byte[0], false);
                    break;
                case 1001: // CreateBattleRequest
                    handlePvpCreateBattle(conn, payload);
                    break;
                case 1002: // JoinToBattle
                    handlePvpJoinToBattle(conn, payload);
                    break;
                case 1023: // ReadyForBattle
                    handlePvpReadyForBattle(conn, payload);
                    break;
                case 1003: // RejectBattleOffer
                    handlePvpRejectBattleOffer(conn, payload);
                    break;
                case 1004: // CancelBattle
                    handlePvpCancelBattle(conn, payload);
                    break;
                case 1006: // PvpDropPlayer
                    handlePvpDropPlayer(conn, payload);
                    break;
                case 1007: // PvpActionEx — ретрансляция партнёрам
                    handlePvpActionEx(conn, payload);
                    break;
                case 1014: // PvpEndTurn
                    handlePvpEndTurn(conn, payload, true);
                    break;
                case 1017: // PvpEndTurnResponse
                    handlePvpEndTurn(conn, payload, false);
                    break;
                case 1008: // WidenSearch
                    log("PVP " + conn.peer + " WidenSearch ignored");
                    break;
                case 17: { // PvpChatMessage — пересылаем партнёрам
                    synchronized (STATE_LOCK) {
                        PvpBattle b = conn.battle;
                        if (b != null) {
                            for (PvpConn c : b.conns) {
                                if (c != null && c != conn && !c.closed) {
                                    c.send(17, payload, false);
                                }
                            }
                        }
                    }
                    break;
                }
                default:
                    log("PVP " + conn.peer + " unhandled id=" + id + " (" + cmdName(id) + ")");
                    break;
            }
        } catch (Exception e) {
            log("PVP " + conn.peer + " error handling id=" + id + ": " + e);
            e.printStackTrace(System.out);
        }
    }

    // Соло-баланс для «боссов с друзьями» (кооп-боссы 101..105) и супербоссов (missionIds.length == 2):
    // только если в бою один человеческий отряд (соло/«Напарник»/случайный напарник не нашёлся).
    // По LAN с другим игроком (humanSquads >= 2 или players.size() > 1) баланс не меняется.
    private static final double SOLO_BOSS_ATTACK_MULT = 2.0;
    private static final double SOLO_BOSS_ARMOR_MULT = 2.0;

    private static int buffSoloBossStat(int value, double mult) {
        if (value <= 0) {
            return value;
        }
        int v = (int) Math.round(value * mult);
        // armor/attack в WormStructure пишутся/читаются как signed byte, поэтому не выше 127.
        if (v > 127) {
            v = 127;
        }
        return v;
    }

    private static boolean isSoloBossBalanceBattle(PvpBattle b) {
        if (b == null || b.missionIds == null) {
            return false;
        }
        boolean bossMode = false;
        if (b.missionIds.length == 2) {
            bossMode = true; // супербоссы (героические миссии)
        } else if (b.missionIds.length == 1 && b.missionIds[0] >= 101 && b.missionIds[0] <= 105) {
            bossMode = true; // «боссы с друзьями» (кооп-боссы §_-02V§)
        }
        if (!bossMode) {
            return false;
        }
        // Соло: ровно один профиль/отряд, второй игрок (реальный LAN-друг) не участвует.
        return b.humanSquads <= 1 && b.players.size() <= 1;
    }

    private static void writePvpProfileStructure(DataOutputStream out, ProfileData d, int playerNum, int teamNum) throws IOException {
        writePvpProfileStructure(out, d, playerNum, teamNum, false);
    }

    private static void writePvpProfileStructure(DataOutputStream out, ProfileData d, int playerNum, int teamNum,
                                                 boolean soloBossBalance) throws IOException {
        // Базовая часть UserProfileStructure: только игрок + активные наёмники (без неактивных).
        ProfileData tmp = new ProfileData();
        tmp.id = d.id;
        tmp.money = d.money;
        tmp.realMoney = d.realMoney;
        tmp.rating = d.rating;
        tmp.level = d.level;
        tmp.experience = d.experience;
        tmp.hatId = d.hatId;
        tmp.artifactId = d.artifactId;
        tmp.raceId = d.raceId;
        tmp.armor = d.armor;
        tmp.attack = d.attack;
        tmp.name = d.name;
        tmp.reaction = d.reaction;
        tmp.weapons = d.weapons;
        tmp.recipes = d.recipes;
        tmp.stuff = d.stuff;
        tmp.loginId = d.loginId;
        tmp.vipExpiryTime = d.vipExpiryTime;
        tmp.team = new ArrayList<TeamMember>();
        for (TeamMember tm : d.team) {
            if (tm.active && GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                tmp.team.add(tm);
            }
        }
        writeUserProfileStructureData(out, tmp, socialIdsFor(d), soloBossBalance);
        // Дополнительные поля PvpProfileStructure (после bestRank)
        out.writeUTF(d.name == null ? "Player" : d.name); // socialName
        out.writeByte(11);                                // socialNetworkId (MOBILE_ANDROID)
        out.writeByte(playerNum & 0xFF);                  // playerNum
        out.writeByte(teamNum & 0xFF);                    // teamNum
        out.writeInt(d.rating);                           // dailyRating
        out.writeShort(0);                                // backpackConf ShortArray
        // activeTeamMembers StructureArray<WormStructure>: сам игрок + активные наёмники.
        // Клиент (§_-1h§.§_-J2§) фильтрует team по ownerId из activeTeamMembers; если не включить
        // игрока, клиент выбрасывает его из отряда, и в бой выходит не весь отряд.
        int activeCount = 1;
        for (TeamMember tm : tmp.team) {
            if (GameCatalog.mercs.containsKey(Integer.valueOf(tm.id))) {
                activeCount++;
            }
        }
        out.writeShort(activeCount);
        int playerArmor = soloBossBalance ? buffSoloBossStat(d.armor, SOLO_BOSS_ARMOR_MULT) : d.armor;
        int playerAttack = soloBossBalance ? buffSoloBossStat(d.attack, SOLO_BOSS_ATTACK_MULT) : d.attack;
        writeWormEntry(out, d.id, playerArmor, playerAttack, d.level, d.experience, d.hatId, d.raceId,
                d.artifactId, d.name, 0, true);
        for (TeamMember tm : tmp.team) {
            GameCatalog.Merc merc = GameCatalog.mercs.get(Integer.valueOf(tm.id));
            if (merc == null) {
                continue;
            }
            int mercArmor = soloBossBalance ? buffSoloBossStat(merc.armor, SOLO_BOSS_ARMOR_MULT) : merc.armor;
            int mercAttack = soloBossBalance ? buffSoloBossStat(merc.attack, SOLO_BOSS_ATTACK_MULT) : merc.attack;
            writeWormEntry(out, merc.id, mercArmor, mercAttack, merc.level, 0,
                    teamHatId(tm, merc), merc.race, teamArtifactId(tm, merc), merc.name, tm.type, true);
        }
        out.writeShort(0);                                // seasonsBestRank ByteArray (count = 0)
    }

    private static int findHeroicIndex(ProfileData host, int[] missionIds, int mapId) {
        int[][] combos = host.lastHeroicCombos;
        int[] maps = host.lastHeroicMaps;
        if (combos == null || maps == null || combos.length != maps.length) {
            combos = buildHeroicCombos(host.curSoloMissionId, currentHeroicDay());
            maps = new int[combos.length];
            for (int i = 0; i < combos.length; i++) {
                maps[i] = heroicMapFor(combos[i]);
            }
        }
        int fallback = -1;
        for (int i = 0; i < combos.length; i++) {
            if (combos[i].length == missionIds.length && combos[i][0] == missionIds[0] && combos[i][1] == missionIds[1]) {
                if (maps[i] == mapId) {
                    return i;
                }
                if (fallback < 0) {
                    fallback = i;
                }
            }
        }
        return fallback >= 0 ? fallback : 0;
    }

    private static byte[] buildReagentsForBattle(PvpBattle b) {
        if (b.missionIds.length == 2) {
            int idx = Math.max(0, Math.min(HEROIC_REWARDS.length - 1, b.heroicIndex));
            int badge = HEROIC_REWARDS[idx][3];
            byte[] r = new byte[badge];
            Arrays.fill(r, (byte) REAGENT_WORMIX_BADGE);
            return r;
        }
        return new byte[0];
    }

    private static byte[] buildCallToBattlePayload(ProfileData host, PvpBattle b) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(host.id);                 // profileId (инициатор)
        out.writeShort((short) b.battleType);
        out.writeInt(b.battleId);
        out.writeInt(b.mapId);
        out.writeShort(b.missionIds.length);
        for (int mid : b.missionIds) {
            out.writeShort((short) mid);
        }
        boolean soloBossBalance = isSoloBossBalanceBattle(b);
        out.writeShort(b.players.size());
        for (int i = 0; i < b.players.size(); i++) {
            out.writeShort(1);
            int team = i < b.teamNums.size() ? b.teamNums.get(i).intValue() : 0;
            writePvpProfileStructure(out, b.players.get(i), i, team, soloBossBalance);
        }
        out.writeUTF("{\"isRandomWeapons\":false,\"isRandomMap\":false}");
        out.writeShort((short) b.questId);
        out.flush();
        return baos.toByteArray();
    }

    private static byte[] buildBattleCreatedPayload(PvpBattle b) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(baos);
        out.writeShort((short) b.battleType);
        out.writeInt(b.battleId);
        out.writeShort((short) b.wagerId);
        out.writeInt(b.mapId);
        out.writeShort(b.missionIds.length);
        for (int mid : b.missionIds) {
            out.writeShort((short) mid);
        }
        boolean soloBossBalance = isSoloBossBalanceBattle(b);
        out.writeShort(b.players.size());
        for (int i = 0; i < b.players.size(); i++) {
            out.writeShort(1);
            int team = i < b.teamNums.size() ? b.teamNums.get(i).intValue() : 0;
            writePvpProfileStructure(out, b.players.get(i), i, team, soloBossBalance);
        }
        out.writeInt(b.seed);
        out.writeShort(b.reagentsForBattle.length);
        for (byte r : b.reagentsForBattle) {
            out.writeByte(r);
        }
        out.writeShort((short) b.questId);
        // preCalculatedPoints: для ранговых PvP-боёв (ставки) — 3 структуры: победа / поражение / ничья.
        if (b.battleType >= 4 && b.battleType <= 8) {
            out.writeShort(3);
            int[] points = { PVP_RATING_WIN, PVP_RATING_LOSE, 0 };
            for (int pts : points) {
                out.writeShort(1);
                out.writeInt(pts);  // ratingPoints
                out.writeInt(0);    // rankPoints
            }
        } else {
            out.writeShort(0);
        }
        out.flush();
        return baos.toByteArray();
    }

    private static ProfileData findProfileById(int id) {
        for (ProfileData p : gProfiles) {
            if (p.id == id) {
                return p;
            }
        }
        return null;
    }

    private static void pvpEnsureBattleArrays(PvpBattle b, int n) {
        if (b.ready.length < n) {
            boolean[] nr = new boolean[n];
            boolean[] ns = new boolean[n];
            boolean[] na = new boolean[n];
            System.arraycopy(b.ready, 0, nr, 0, b.ready.length);
            System.arraycopy(b.surrender, 0, ns, 0, b.surrender.length);
            System.arraycopy(b.rewardsApplied, 0, na, 0, b.rewardsApplied.length);
            b.ready = nr;
            b.surrender = ns;
            b.rewardsApplied = na;
        }
    }

    private static void pvpSendBattleCreatedToAll(PvpBattle b) {
        try {
            byte[] payload = buildBattleCreatedPayload(b);
            boolean soloBossBalance = isSoloBossBalanceBattle(b);
            for (int i = 0; i < b.conns.size(); i++) {
                PvpConn c = b.conns.get(i);
                if (c != null && !c.closed) {
                    c.send(2006, payload, true); // BattleCreated + MD5 (isSecure)
                    log("PVP battle " + b.battleId + ": BattleCreated -> playerNum=" + i + " (" + c.peer + ")"
                            + (soloBossBalance ? " [soloBossBalance atk x" + SOLO_BOSS_ATTACK_MULT + " armor x" + SOLO_BOSS_ARMOR_MULT + "]" : ""));
                }
            }
        } catch (IOException e) {
            log("PVP buildBattleCreatedPayload error: " + e);
        }
    }

    private static void pvpSendBattleCreationFailure(PvpConn conn, PvpBattle b, int refUserId, int reason) {
        if (conn == null || conn.closed) {
            return;
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeInt(b != null ? b.battleId : 0);
            out.writeInt(refUserId);
            out.writeByte(11); // socialNetId
            out.writeShort((short) reason);
            out.flush();
            conn.send(2003, baos.toByteArray(), false);
        } catch (IOException e) {
            log("PVP BattleCreationFailure error: " + e);
        }
    }

    private static void handlePvpCreateBattle(PvpConn conn, byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int profileId = in.readInt();
            String profileSocialId = in.readUTF();
            int socialNetworkId = in.readByte() & 0xFF;
            String authKey = in.readUTF();
            String playerName = in.readUTF();
            int mainServerId = in.readShort();
            int battleType = in.readShort();
            int mapId = in.readInt();
            int wagerId = in.readShort();
            int missionCount = in.readUnsignedShort();
            final int[] missionIds = new int[missionCount];
            for (int i = 0; i < missionCount; i++) {
                missionIds[i] = in.readShort();
            }
            int playerCount = in.readUnsignedShort();
            final List<Integer> playerIds = new ArrayList<Integer>();
            for (int i = 0; i < playerCount; i++) {
                playerIds.add(Integer.valueOf(in.readInt()));
            }
            int teamCount = in.readUnsignedShort();
            final List<Integer> teamIds = new ArrayList<Integer>();
            for (int i = 0; i < teamCount; i++) {
                teamIds.add(Integer.valueOf(in.readByte() & 0xFF));
            }
            String paramsJson = in.readUTF();
            int questId = in.readShort();
            int friendSocialNetId = in.readByte() & 0xFF;
            synchronized (STATE_LOCK) {
                ProfileData host = findProfileById(profileId);
                if (host == null) {
                    log("PVP CreateBattleRequest: host profile " + profileId + " not found, ignoring");
                    return;
                }
                conn.profile = host;
                conn.peerIp = conn.peerIp != null ? conn.peerIp : "";
                log("PVP CreateBattleRequest: host=" + host.id + " (" + host.name + ") type=" + battleType
                        + " map=" + mapId + " wager=" + wagerId + " missions=" + Arrays.toString(missionIds)
                        + " playerIds=" + playerIds + " teamIds=" + teamIds + " quest=" + questId
                        + " friendSocialNetId=" + friendSocialNetId + " params=" + paramsJson);
                PvpBattle b = new PvpBattle();
                b.battleId = gNextPvpBattleId++;
                b.battleType = battleType;
                b.mapId = mapId;
                b.wagerId = wagerId;
                b.questId = questId;
                b.missionIds = missionIds;
                b.seed = RANDOM.nextInt(Integer.MAX_VALUE);
                b.players.add(host);
                b.conns.add(conn);
                b.teamNums.add(Integer.valueOf(0));
                conn.battle = b;
                conn.playerNum = 0;
                if (missionIds.length == 2) {
                    b.heroicIndex = findHeroicIndex(host, missionIds, mapId);
                }
                b.reagentsForBattle = buildReagentsForBattle(b);
                gPvpBattles.put(Integer.valueOf(b.battleId), b);
                log("PVP battle " + b.battleId + " created: type=" + battleType + " map=" + mapId
                        + " missions=" + Arrays.toString(missionIds)
                        + (missionIds.length == 2 ? (" heroicIndex=" + b.heroicIndex + " reagents=" + b.reagentsForBattle.length) : ""));
                boolean friendBattle = (battleType == PVP_BATTLE_TYPE_PVE_FRIEND || battleType == 3 /* FRIEND_PVP */);
                if (friendBattle && playerIds.size() >= 2 && playerIds.get(1).intValue() != host.id) {
                    int friendId = playerIds.get(1).intValue();
                    ProfileData friend = findProfileById(friendId);
                    if (friend != null) {
                        b.players.add(friend);
                        b.conns.add(null);
                        b.teamNums.add(Integer.valueOf(battleType == 3 ? 1 : 0));
                        b.ready = new boolean[2];
                        b.surrender = new boolean[2];
                        b.rewardsApplied = new boolean[2];
                        b.humanSquads = 2;
                        byte[] call = buildCallToBattlePayload(host, b);
                        // Хосту — CallToBattle на его PvP-сокет (он ждёт его после CreateBattleRequest).
                        conn.send(2002, call, false);
                        // Другу — CallToBattle на main HTTP (отложенный push, уйдёт с ближайшим Ping/запросом).
                        friend.pendingFrames.add(buildFrame(2002, call, false));
                        log("PVP battle " + b.battleId + ": CallToBattle -> host socket (" + conn.peer
                                + "), queued for friend profile " + friend.id + " (" + friend.name + ")");
                    } else if (friendId == SYNTHETIC_PARTNER_ID && battleType == PVP_BATTLE_TYPE_PVE_FRIEND) {
                        // Выбран «Напарник»-заглушка: запускаем бой как одиночный (PVE_FRIEND).
                        b.ready = new boolean[1];
                        b.surrender = new boolean[1];
                        b.rewardsApplied = new boolean[1];
                        b.humanSquads = 1;
                        byte[] call = buildCallToBattlePayload(host, b);
                        conn.send(2002, call, false);
                        final PvpBattle fb = b;
                        final PvpConn fc = conn;
                        Thread delayed = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    Thread.sleep(600);
                                } catch (InterruptedException ignored) {
                                }
                                synchronized (STATE_LOCK) {
                                    if (fc.battle == fb && !fb.started && gPvpBattles.get(Integer.valueOf(fb.battleId)) == fb) {
                                        log("PVP battle " + fb.battleId + ": synthetic partner -> start solo PVE_FRIEND");
                                        pvpSendBattleCreatedToAll(fb);
                                    }
                                }
                            }
                        }, "wormix-pvp-partner-delay");
                        delayed.setDaemon(true);
                        delayed.start();
                        log("PVP battle " + b.battleId + ": synthetic partner, CallToBattle -> host, BattleCreated delayed");
                    } else {
                        // Друг не найден (оффлайн) — сообщаем ошибку OFFLINE.
                        log("PVP battle " + b.battleId + ": friend profile " + friendId + " not found -> OFFLINE");
                        gPvpBattles.remove(Integer.valueOf(b.battleId));
                        conn.battle = null;
                        conn.playerNum = -1;
                        pvpSendBattleCreationFailure(conn, b, friendId, 3); // OFFLINE
                    }
                } else if (friendBattle) {
                    // FRIEND_PVP или PVE_FRIEND без корректного id друга.
                    log("PVP battle " + b.battleId + ": friend battle without valid friend -> OFFLINE");
                    gPvpBattles.remove(Integer.valueOf(b.battleId));
                    conn.battle = null;
                    conn.playerNum = -1;
                    pvpSendBattleCreationFailure(conn, b, host.id, 3);
                } else if (battleType >= 4 && battleType <= 8) {
                    // Ранговые PvP-бои (ставки): дуэль 1v1 / 2x2 — очередь подбора соперников.
                    // 2x2 с приглашённым другом (playerIds >= 2) требует ещё двух игроков-соперников — в LAN-прототипе не поддерживается.
                    if (playerIds.size() >= 2) {
                        log("PVP battle " + b.battleId + ": wager battle with friend (type=" + battleType
                                + ", playerIds=" + playerIds + ") not supported -> CLIENT_ERROR");
                        gPvpBattles.remove(Integer.valueOf(b.battleId));
                        conn.battle = null;
                        conn.playerNum = -1;
                        pvpSendBattleCreationFailure(conn, b, host.id, 8);
                    } else {
                        handlePvpWagerQueue(conn, host, b, battleType, wagerId, mapId);
                        return;
                    }
                } else if (battleType == PVP_BATTLE_TYPE_PVE_PARTNER) {
                    // «Случайный напарник»: ищем в очереди второго игрока на того же босса/карту.
                    PvpBattle partner = null;
                    for (int qi = 0; qi < gPvpPartnerQueue.size(); ) {
                        PvpBattle w = gPvpPartnerQueue.get(qi);
                        PvpConn wc = (w.conns.size() > 0) ? w.conns.get(0) : null;
                        if (w.started || w.players.size() != 1 || wc == null || wc.closed || gPvpBattles.get(Integer.valueOf(w.battleId)) != w) {
                            gPvpPartnerQueue.remove(qi);
                            continue;
                        }
                        if (w.battleType == battleType && w.mapId == mapId && w.wagerId == wagerId
                                && Arrays.equals(w.missionIds, missionIds)) {
                            partner = w;
                            break;
                        }
                        qi++;
                    }
                    if (partner != null) {
                        gPvpPartnerQueue.remove(partner);
                        // Отменяем только что созданный одиночный бой второго игрока и присоединяем его к ожидающему.
                        gPvpBattles.remove(Integer.valueOf(b.battleId));
                        partner.players.add(host);
                        partner.conns.add(conn);
                        partner.teamNums.add(Integer.valueOf(0));
                        pvpEnsureBattleArrays(partner, 2);
                        partner.humanSquads = 2;
                        conn.battle = partner;
                        conn.playerNum = 1;
                        log("PVP battle " + partner.battleId + ": random partner MATCHED host=" + partner.players.get(0).id
                                + " (" + partner.players.get(0).name + ") + partner=" + host.id + " (" + host.name + ")");
                        pvpSendBattleCreatedToAll(partner);
                    } else {
                        // Ждём второго игрока PVP_PARTNER_WAIT_MS; если никто не присоединился — стартуем одиночный онлайн-бой.
                        b.ready = new boolean[1];
                        b.surrender = new boolean[1];
                        b.rewardsApplied = new boolean[1];
                        b.humanSquads = 1;
                        gPvpPartnerQueue.add(b);
                        final PvpBattle fb = b;
                        Thread timer = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    Thread.sleep(PVP_PARTNER_WAIT_MS);
                                } catch (InterruptedException ignored) {
                                }
                                synchronized (STATE_LOCK) {
                                    if (gPvpPartnerQueue.remove(fb)) {
                                        PvpConn fc = (fb.conns.size() > 0) ? fb.conns.get(0) : null;
                                        if (!fb.started && fb.players.size() == 1 && gPvpBattles.get(Integer.valueOf(fb.battleId)) == fb
                                                && fc != null && !fc.closed) {
                                            log("PVP battle " + fb.battleId + ": random partner timeout -> solo PVE_PARTNER");
                                            pvpSendBattleCreatedToAll(fb);
                                        }
                                    }
                                }
                            }
                        }, "wormix-pvp-partner-timeout");
                        timer.setDaemon(true);
                        timer.start();
                        log("PVP battle " + b.battleId + ": waiting for random partner (" + PVP_PARTNER_WAIT_MS + " ms), host=" + host.id
                                + " (" + host.name + ") map=" + mapId + " missions=" + Arrays.toString(missionIds));
                    }
                } else {
                    // Прочие одиночные бои: сразу BattleCreated.
                    b.ready = new boolean[1];
                    b.surrender = new boolean[1];
                    b.rewardsApplied = new boolean[1];
                    b.humanSquads = 1;
                    pvpSendBattleCreatedToAll(b);
                }
            }
        } catch (Exception e) {
            log("PVP CreateBattleRequest parse error: " + e + " raw=" + hexPreview(payload, 80));
        }
    }

    // Ранговые PvP-бои (ставки): battleType 4 (дуэль 1v1) — 2 игрока, teams [0,1];
    // battleType 6 (2x2) — 4 игрока, teams [0,0,1,1]. Остальные (5/7/8) пока не поддерживаются.
    private static void handlePvpWagerQueue(PvpConn conn, ProfileData host, PvpBattle b, int battleType, int wagerId, int mapId) {
        int needed;
        if (battleType == 4) {
            needed = 2;
        } else if (battleType == 6) {
            needed = 4;
        } else {
            log("PVP battle " + b.battleId + ": wager battleType=" + battleType + " not supported -> failure");
            gPvpBattles.remove(Integer.valueOf(b.battleId));
            conn.battle = null;
            conn.playerNum = -1;
            pvpSendBattleCreationFailure(conn, b, host.id, 8); // CLIENT_ERROR
            return;
        }
        if (pvpWagerInfo(wagerId) == null) {
            log("PVP battle " + b.battleId + ": unknown wagerId=" + wagerId + " -> failure");
            gPvpBattles.remove(Integer.valueOf(b.battleId));
            conn.battle = null;
            conn.playerNum = -1;
            pvpSendBattleCreationFailure(conn, b, host.id, 8);
            return;
        }
        // чистим устаревшие записи очереди
        for (int qi = 0; qi < gPvpWagerQueue.size(); ) {
            PvpBattle w = gPvpWagerQueue.get(qi);
            boolean stale = w.started || gPvpBattles.get(Integer.valueOf(w.battleId)) != w
                    || w.players.size() >= needed || w.players.size() != w.conns.size();
            if (!stale) {
                for (PvpConn c : w.conns) {
                    if (c == null || c.closed) {
                        stale = true;
                        break;
                    }
                }
            }
            if (stale) {
                gPvpWagerQueue.remove(qi);
            } else {
                qi++;
            }
        }
        PvpBattle waiting = null;
        for (PvpBattle w : gPvpWagerQueue) {
            if (w.battleType == battleType && w.wagerId == wagerId && w.players.size() < needed && !w.started) {
                waiting = w;
                break;
            }
        }
        if (waiting != null) {
            // Второй (или следующий) игрок присоединяется к ожидающему бою; только что созданный b отбрасываем.
            gPvpBattles.remove(Integer.valueOf(b.battleId));
            int idx = waiting.players.size();
            waiting.players.add(host);
            waiting.conns.add(conn);
            waiting.teamNums.add(Integer.valueOf(0));
            conn.battle = waiting;
            conn.playerNum = idx;
            pvpEnsureBattleArrays(waiting, waiting.players.size());
            log("PVP battle " + waiting.battleId + ": wager queue " + waiting.players.size() + "/" + needed
                    + " joined player=" + host.id + " (" + host.name + ") type=" + battleType + " wager=" + wagerId);
            if (waiting.players.size() >= needed) {
                gPvpWagerQueue.remove(waiting);
                waiting.humanSquads = waiting.players.size();
                waiting.teamNums.clear();
                if (battleType == 4) {
                    waiting.teamNums.add(Integer.valueOf(0));
                    waiting.teamNums.add(Integer.valueOf(1));
                } else { // 2x2
                    waiting.teamNums.add(Integer.valueOf(0));
                    waiting.teamNums.add(Integer.valueOf(0));
                    waiting.teamNums.add(Integer.valueOf(1));
                    waiting.teamNums.add(Integer.valueOf(1));
                }
                StringBuilder names = new StringBuilder();
                for (ProfileData pd : waiting.players) {
                    if (names.length() > 0) {
                        names.append(" vs ");
                    }
                    names.append(pd.id).append("(").append(pd.name).append(")");
                }
                log("PVP battle " + waiting.battleId + ": wager MATCHED [" + names + "] type=" + battleType
                        + " wager=" + wagerId + " teams=" + waiting.teamNums + " map=" + waiting.mapId);
                pvpSendBattleCreatedToAll(waiting);
            }
        } else {
            // Ставим в очередь; BattleCreated уйдёт, когда наберётся нужное число игроков.
            b.wagerId = wagerId;
            b.teamNums.clear();
            b.teamNums.add(Integer.valueOf(0));
            b.ready = new boolean[1];
            b.surrender = new boolean[1];
            b.rewardsApplied = new boolean[1];
            b.humanSquads = 1;
            gPvpWagerQueue.add(b);
            log("PVP battle " + b.battleId + ": wager queue 1/" + needed + " type=" + battleType
                    + " wager=" + wagerId + " map=" + mapId + " player=" + host.id + " (" + host.name + ")");
        }
    }

    private static void handlePvpJoinToBattle(PvpConn conn, byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int profileId = in.readInt();
            String profileSocialId = in.readUTF();
            int socialNetworkId = in.readByte() & 0xFF;
            String authKey = in.readUTF();
            String playerName = in.readUTF();
            int mainServerId = in.readShort();
            int battleId = in.readInt();
            synchronized (STATE_LOCK) {
                PvpBattle b = gPvpBattles.get(Integer.valueOf(battleId));
                ProfileData prof = findProfileById(profileId);
                log("PVP JoinToBattle: profile=" + profileId + " battle=" + battleId + " found=" + (b != null) + " profileFound=" + (prof != null));
                if (b == null || prof == null) {
                    pvpSendBattleCreationFailure(conn, b, profileId, 6); // CANCELED
                    return;
                }
                int idx = -1;
                for (int i = 0; i < b.players.size(); i++) {
                    if (b.players.get(i).id == profileId) {
                        idx = i;
                        break;
                    }
                }
                if (idx < 0) {
                    log("PVP JoinToBattle: profile " + profileId + " not in battle " + battleId);
                    pvpSendBattleCreationFailure(conn, b, profileId, 8);
                    return;
                }
                conn.profile = prof;
                conn.battle = b;
                conn.playerNum = idx;
                b.conns.set(idx, conn);
                log("PVP battle " + b.battleId + ": playerNum=" + idx + " joined (" + prof.name + ", " + conn.peer + ")");
                pvpSendBattleCreatedToAll(b);
            }
        } catch (Exception e) {
            log("PVP JoinToBattle parse error: " + e + " raw=" + hexPreview(payload, 80));
        }
    }

    private static void handlePvpReadyForBattle(PvpConn conn, byte[] payload) {
        try {
            int battleId = payload.length >= 4 ? new DataInputStream(new ByteArrayInputStream(payload)).readInt() : 0;
            synchronized (STATE_LOCK) {
                PvpBattle b = conn.battle;
                if (b == null) {
                    b = gPvpBattles.get(Integer.valueOf(battleId));
                }
                if (b == null || conn.playerNum < 0 || conn.playerNum >= b.players.size()) {
                    log("PVP ReadyForBattle: battle=" + battleId + " conn has no battle");
                    return;
                }
                if (conn.battle == null) {
                    conn.battle = b;
                }
                if (b.ready.length < b.players.size()) {
                    boolean[] nr = new boolean[b.players.size()];
                    boolean[] ns = new boolean[b.players.size()];
                    boolean[] na = new boolean[b.players.size()];
                    System.arraycopy(b.ready, 0, nr, 0, b.ready.length);
                    System.arraycopy(b.surrender, 0, ns, 0, b.surrender.length);
                    System.arraycopy(b.rewardsApplied, 0, na, 0, b.rewardsApplied.length);
                    b.ready = nr;
                    b.surrender = ns;
                    b.rewardsApplied = na;
                }
                b.ready[conn.playerNum] = true;
                log("PVP battle " + b.battleId + ": ReadyForBattle from playerNum=" + conn.playerNum + " (" + conn.peer + ")");
                boolean all = !b.started && b.conns.size() == b.players.size();
                if (all) {
                    for (int i = 0; i < b.players.size(); i++) {
                        if (b.conns.get(i) == null || !b.ready[i]) {
                            all = false;
                            break;
                        }
                    }
                }
                if (all) {
                    b.started = true;
                    b.currentTurn = 1;
                    b.endedThisTurn.clear();
                    b.deadSquads.clear();
                    for (int i = 0; i < b.players.size(); i++) {
                        PvpConn c = b.conns.get(i);
                        if (c == null || c.closed) {
                            continue;
                        }
                        ProfileData pl = b.players.get(i);
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        DataOutputStream out = new DataOutputStream(baos);
                        out.writeInt(b.battleId);
                        out.writeUTF(pl.sessionKey == null || pl.sessionKey.length() == 0 ? SESSION_KEY : pl.sessionKey);
                        out.writeByte(i & 0xFF);
                        out.flush();
                        c.send(2001, baos.toByteArray(), false); // pvp.ex.StartBattle (без MD5)
                        log("PVP battle " + b.battleId + ": pvp.ex.StartBattle -> playerNum=" + i + " (" + c.peer + ")");
                    }
                }
            }
        } catch (Exception e) {
            log("PVP ReadyForBattle error: " + e);
        }
    }

    private static void handlePvpRejectBattleOffer(PvpConn conn, byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int profileId = in.readInt();
            in.readUTF();
            in.readByte();
            in.readUTF();
            in.readUTF();
            in.readShort();
            int battleId = in.readInt();
            boolean manual = in.readByte() != 0;
            synchronized (STATE_LOCK) {
                PvpBattle b = gPvpBattles.get(Integer.valueOf(battleId));
                log("PVP RejectBattleOffer: profile=" + profileId + " battle=" + battleId + " manual=" + manual);
                if (b != null && !b.started) {
                    for (int i = 0; i < b.players.size(); i++) {
                        PvpConn c = b.conns.get(i);
                        if (c != null && c != conn && b.players.get(i).id != profileId) {
                            pvpSendBattleCreationFailure(c, b, profileId, 2); // REJECTED
                        }
                    }
                    gPvpBattles.remove(Integer.valueOf(battleId));
                }
            }
        } catch (Exception e) {
            log("PVP RejectBattleOffer parse error: " + e);
        }
    }

    private static void handlePvpCancelBattle(PvpConn conn, byte[] payload) {
        try {
            int battleId = payload.length >= 4 ? new DataInputStream(new ByteArrayInputStream(payload)).readInt() : 0;
            synchronized (STATE_LOCK) {
                PvpBattle b = conn.battle != null ? conn.battle : gPvpBattles.get(Integer.valueOf(battleId));
                log("PVP CancelBattle: battle=" + battleId + " by " + conn.peer + " started=" + (b != null && b.started));
                if (b != null) {
                    gPvpPartnerQueue.remove(b);
                    gPvpWagerQueue.remove(b);
                    if (!b.started) {
                        for (int i = 0; i < b.conns.size(); i++) {
                            PvpConn c = b.conns.get(i);
                            if (c != null && c != conn && !c.closed) {
                                pvpSendBattleCreationFailure(c, b, b.players.get(i).id, 6); // CANCELED
                            }
                        }
                    }
                    for (int i = 0; i < b.conns.size(); i++) {
                        if (b.conns.get(i) == conn) {
                            b.conns.set(i, null);
                        }
                    }
                    conn.battle = null;
                    conn.playerNum = -1;
                    boolean any = false;
                    for (PvpConn c : b.conns) {
                        if (c != null && !c.closed) {
                            any = true;
                        }
                    }
                    if (!any || !b.started) {
                        gPvpBattles.remove(Integer.valueOf(b.battleId));
                    }
                }
            }
        } catch (Exception e) {
            log("PVP CancelBattle parse error: " + e);
        }
    }

    private static void handlePvpDropPlayer(PvpConn conn, byte[] payload) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int playerNum = in.readByte() & 0xFF;
            int battleId = in.readInt();
            int type = in.readShort();
            synchronized (STATE_LOCK) {
                PvpBattle b = conn.battle;
                log("PVP PvpDropPlayer: battle=" + battleId + " playerNum=" + playerNum + " type=" + type + " from " + conn.peer);
                if (b != null && conn.playerNum >= 0 && conn.playerNum < b.surrender.length) {
                    b.surrender[conn.playerNum] = true;
                    if (b.battleType >= 4 && b.battleType <= 8 && b.players.size() >= 2) {
                        // Сдача в ранговом PvP-бое: соперник побеждает (шлём ему PvpEndBattle WINNER).
                        int team = conn.playerNum < b.teamNums.size() ? b.teamNums.get(conn.playerNum).intValue() : 0;
                        Set<Integer> teams = new HashSet<Integer>();
                        for (Integer t : b.teamNums) {
                            teams.add(t);
                        }
                        if (teams.size() == 2) {
                            int otherTeam = -1;
                            for (Integer t : teams) {
                                if (t.intValue() != team) {
                                    otherTeam = t.intValue();
                                }
                            }
                            b.forcedWinnerTeam = otherTeam;
                            log("PVP battle " + b.battleId + ": playerNum=" + conn.playerNum
                                    + " surrendered -> winner team " + otherTeam);
                            try {
                                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                DataOutputStream out = new DataOutputStream(baos);
                                out.writeInt(b.battleId);
                                out.writeShort((short) b.currentTurn);
                                out.writeShort(0);
                                out.writeShort(0); // battleResult = WINNER
                                out.writeInt(0);
                                out.writeInt(0);
                                out.writeByte(1);  // confirmed
                                out.flush();
                                byte[] endPayload = baos.toByteArray();
                                for (int i = 0; i < b.conns.size(); i++) {
                                    PvpConn c = b.conns.get(i);
                                    if (c != null && c != conn && !c.closed) {
                                        c.send(1021, endPayload, true); // PvpEndBattle + MD5
                                        log("PVP battle " + b.battleId + ": PvpEndBattle(WINNER) -> playerNum=" + i);
                                    }
                                }
                            } catch (IOException ioe) {
                                log("PVP PvpEndBattle build error: " + ioe);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log("PVP PvpDropPlayer parse error: " + e);
        }
    }

    private static void handlePvpActionEx(PvpConn conn, byte[] payload) {
        synchronized (STATE_LOCK) {
            PvpBattle b = conn.battle;
            if (b == null) {
                return;
            }
            for (int i = 0; i < b.conns.size(); i++) {
                PvpConn c = b.conns.get(i);
                if (c != null && c != conn && !c.closed) {
                    c.send(1007, payload, false); // payload уже с MD5 отправителя
                }
            }
        }
    }

    private static void pvpCollectDeadSquads(PvpBattle b, byte[] payload, int offset) {
        if (offset + 2 > payload.length) {
            return;
        }
        int count = ((payload[offset] & 0xFF) << 8) | (payload[offset + 1] & 0xFF);
        int pos = offset + 2;
        for (int i = 0; i < count && pos < payload.length; i++, pos++) {
            int squad = payload[pos] & 0xFF;
            if (b.deadSquads.add(Integer.valueOf(squad))) {
                log("PVP battle " + b.battleId + ": squad #" + squad + " died (humanSquads=" + b.humanSquads + ")");
            }
        }
    }

    private static void pvpCheckTurnComplete(PvpBattle b) {
        if (b == null || !b.started) {
            return;
        }
        if (b.endedThisTurn.size() >= b.players.size()) {
            b.endedThisTurn.clear();
            b.currentTurn++;
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(baos);
                out.writeInt(b.battleId);
                out.writeByte(0);                       // nextPlayerNum (клиент не использует)
                out.writeShort((short) b.currentTurn);  // turnNum
                out.writeShort(0);                      // commandNum
                out.writeShort(0);                      // droppedNums count
                out.flush();
                byte[] payload = baos.toByteArray();
                for (int i = 0; i < b.conns.size(); i++) {
                    PvpConn c = b.conns.get(i);
                    if (c != null && !c.closed) {
                        c.send(1019, payload, true); // PvpStartTurn + MD5
                    }
                }
                log("PVP battle " + b.battleId + ": PvpStartTurn -> turnNum=" + b.currentTurn);
            } catch (IOException e) {
                log("PVP PvpStartTurn build error: " + e);
            }
        }
    }

    private static void handlePvpEndTurn(PvpConn conn, byte[] payload, boolean isEndTurnRequest) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            int turnNum = in.readShort();
            int commandNum = in.readShort();
            int battleId = in.readInt();
            int payloadPlayerNum = -1;
            int droppedOffset;
            if (isEndTurnRequest) {
                payloadPlayerNum = in.readByte() & 0xFF;
                droppedOffset = 9;
            } else {
                droppedOffset = 8;
            }
            synchronized (STATE_LOCK) {
                PvpBattle b = conn.battle;
                if (b == null || !b.started) {
                    return;
                }
                // Пересылаем PvpEndTurn партнёрам (для PvpEndTurnResponse пересылка не нужна).
                if (isEndTurnRequest) {
                    for (int i = 0; i < b.conns.size(); i++) {
                        PvpConn c = b.conns.get(i);
                        if (c != null && c != conn && !c.closed) {
                            c.send(1014, payload, false); // уже с MD5 отправителя
                        }
                    }
                }
                pvpCollectDeadSquads(b, payload, droppedOffset);
                int who = conn.playerNum;
                List<int[]> usedItems = pvpParseEndTurnItems(payload, isEndTurnRequest);
                if (!usedItems.isEmpty()) {
                    pvpDeductEndTurnItems(b, who, usedItems);
                }
                log("PVP battle " + b.battleId + ": " + (isEndTurnRequest ? "PvpEndTurn" : "PvpEndTurnResponse")
                        + " turn=" + turnNum + " cmd=" + commandNum + " from playerNum=" + who
                        + (isEndTurnRequest ? " (payload playerNum=" + payloadPlayerNum + ")" : "")
                        + " usedItems=" + pvpFormatItems(usedItems)
                        + " deadSquads=" + b.deadSquads + " curTurn=" + b.currentTurn);
                if (turnNum == b.currentTurn && who >= 0) {
                    b.endedThisTurn.add(Integer.valueOf(who));
                    pvpCheckTurnComplete(b);
                }
            }
        } catch (Exception e) {
            log("PVP EndTurn parse error: " + e + " raw=" + hexPreview(payload, 60));
        }
    }

    private static String pvpFormatItems(List<int[]> items) {
        if (items == null || items.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(items.get(i)[0]).append('x').append(items.get(i)[1]);
        }
        return sb.append(']').toString();
    }

    /**
     * Достаёт массив WeaponStructure items из PvpEndTurn (1014) / PvpEndTurnResponse (1017):
     * short turnNum, short commandNum, int battleId, [byte playerNum для 1014],
     * ByteArray droppedPlayers, ByteArray collectedReagents, StructureArray<WeaponStructure> items.
     */
    private static List<int[]> pvpParseEndTurnItems(byte[] payload, boolean isEndTurnRequest) {
        List<int[]> items = new ArrayList<int[]>();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
            in.readShort(); // turnNum
            in.readShort(); // commandNum
            in.readInt();   // battleId
            if (isEndTurnRequest) {
                in.readByte(); // playerNum
            }
            int droppedCount = in.readUnsignedShort();
            for (int i = 0; i < droppedCount; i++) {
                in.readByte();
            }
            int reagentCount = in.readUnsignedShort();
            for (int i = 0; i < reagentCount; i++) {
                in.readByte();
            }
            int itemCount = in.readUnsignedShort();
            for (int i = 0; i < itemCount; i++) {
                in.readShort(); // structure marker
                int id = in.readInt();
                int cnt = in.readInt();
                if (id >= 0 && cnt > 0) {
                    items.add(new int[] { id, cnt });
                }
            }
        } catch (Exception e) {
            log("PVP EndTurn items parse warning: " + e + " raw=" + hexPreview(payload, 80));
        }
        return items;
    }

    private static void pvpDeductEndTurnItems(PvpBattle b, int playerNum, List<int[]> usedItems) {
        if (gShuttingDown || usedItems == null || usedItems.isEmpty()
                || playerNum < 0 || playerNum >= b.players.size()) {
            return;
        }
        ProfileData d = b.players.get(playerNum);
        bindProfile(d);
        try {
            int changed = deductUsedItems(usedItems);
            if (changed > 0) {
                saveProfile();
                log("PVP battle " + b.battleId + ": playerNum=" + playerNum + " (" + d.name
                        + ") used items deducted=" + changed + " weapons=" + formatIntMap(pWeapons));
            }
        } finally {
            unbindProfile();
        }
    }

    private static boolean pvpAllHumansDead(PvpBattle b) {
        for (int i = 0; i < b.humanSquads; i++) {
            if (!b.deadSquads.contains(Integer.valueOf(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean pvpAnyEnemyDead(PvpBattle b) {
        for (Integer s : b.deadSquads) {
            if (s.intValue() >= b.humanSquads) {
                return true;
            }
        }
        return false;
    }

    private static void addRewardWeapon(int id, int count) {
        GameCatalog.Item item = GameCatalog.items.get(Integer.valueOf(id));
        boolean inf = item != null && item.infinite;
        Integer cur = pWeapons.get(Integer.valueOf(id));
        if (inf) {
            if (cur == null || cur.intValue() == 0) {
                pWeapons.put(Integer.valueOf(id), Integer.valueOf(-1));
            }
        } else {
            int old = cur == null ? 0 : Math.max(0, cur.intValue());
            pWeapons.put(Integer.valueOf(id), Integer.valueOf(Math.min(10, old + count)));
        }
    }

    private static void applyBattleRewardsOnline(PvpBattle b, int playerNum) {
        if (playerNum < 0 || playerNum >= b.players.size()) {
            return;
        }
        if (b.rewardsApplied.length < b.players.size()) {
            boolean[] na = new boolean[b.players.size()];
            System.arraycopy(b.rewardsApplied, 0, na, 0, b.rewardsApplied.length);
            b.rewardsApplied = na;
        }
        if (b.rewardsApplied[playerNum]) {
            return;
        }
        ProfileData d = b.players.get(playerNum);
        bindProfile(d);
        try {
            int exp = 0;
            int money = 0;
            int ruby = 0;
            int badge = 0;
            int hat = 0;
            int[] weapons = new int[0];
            boolean coopProgress = false;
            String kind;
            if (b.missionIds.length == 2) {
                int idx = Math.max(0, Math.min(HEROIC_REWARDS.length - 1, b.heroicIndex));
                exp = HEROIC_REWARDS[idx][0];
                money = HEROIC_REWARDS[idx][1];
                ruby = HEROIC_REWARDS[idx][2] + 1; // +1 рубин за победу в миссии
                badge = HEROIC_REWARDS[idx][3];
                weapons = HEROIC_WEAPONS[idx];
                kind = "heroic#" + idx;
            } else if (b.missionIds.length == 1 && b.missionIds[0] >= 101 && b.missionIds[0] <= 105) {
                int idx = b.missionIds[0] - 101;
                boolean first = b.missionIds[0] == Math.max(100, pCurCooperativeMissionId) + 1;
                int[] rw = first ? COOP_FIRST_REWARDS[idx] : COOP_REGULAR_REWARDS[idx];
                exp = rw[0];
                money = rw[1];
                ruby = rw[2] + 1; // +1 рубин за победу в миссии
                badge = rw[3];
                hat = rw[4];
                weapons = Arrays.copyOfRange(rw, 5, rw.length);
                coopProgress = true;
                kind = "coop#" + b.missionIds[0] + (first ? "(first)" : "(repeat)");
            } else {
                log("     OnlineBattleRewards: battle " + b.battleId + " missions=" + Arrays.toString(b.missionIds) + " — no reward table, skip");
                return;
            }
            boolean leveledUp = applyExperienceLikeClient(exp);
            pMoney += money + (leveledUp ? LEVEL_UP_MONEY_REWARD : 0);
            pRealMoney += ruby;
            if (hat > 0) {
                pStuff.add(Integer.valueOf(hat));
                if (hat >= 2000) {
                    pArtifactId = hat;
                }
                // автоэкипировку шапки не делаем: клиент сам наденет трофейную шапку, если захочет
            }
            for (int i = 0; i + 1 < weapons.length; i += 2) {
                addRewardWeapon(weapons[i], weapons[i + 1]);
            }
            if (badge > 0) {
                if (REAGENT_WORMIX_BADGE >= 0 && REAGENT_WORMIX_BADGE < pReagentInv.length) {
                    pReagentInv[REAGENT_WORMIX_BADGE] += badge;
                }
            }
            // +1 случайный материал (реагент) за победу в онлайн-миссии (супербосс/кооп-босс),
            // аналогично соло-миссиям (в дополнение к +1 рубину выше).
            int bonusReagent = -1;
            int pick = BONUS_REAGENT_IDS[RANDOM.nextInt(BONUS_REAGENT_IDS.length)];
            if (pick >= 0 && pick < pReagentInv.length) {
                pReagentInv[pick]++;
                bonusReagent = pick;
            }
            if (coopProgress) {
                pCurCooperativeMissionId = Math.max(pCurCooperativeMissionId, b.missionIds[0]);
            }
            b.rewardsApplied[playerNum] = true;
            saveProfile();
            log("     OnlineBattleRewards: profile=" + d.id + " (" + pName + ") battle=" + b.battleId
                    + " kind=" + kind + " exp=" + exp + " money=" + money + " ruby=" + ruby + " badge=" + badge
                    + " hat=" + hat + " weapons=" + Arrays.toString(weapons) + " bonusReagent=" + bonusReagent
                    + " leveledUp=" + leveledUp
                    + " coopProgress=" + pCurCooperativeMissionId + " moneyNow=" + pMoney + " rubyNow=" + pRealMoney);
        } finally {
            unbindProfile();
        }
    }

    private static int pvpWinnerTeam(PvpBattle b) {
        if (b.forcedWinnerTeam >= 0) {
            return b.forcedWinnerTeam;
        }
        Set<Integer> teams = new HashSet<Integer>();
        for (Integer t : b.teamNums) {
            teams.add(t);
        }
        if (teams.size() < 2) {
            return -1;
        }
        List<Integer> alive = new ArrayList<Integer>();
        for (Integer t : teams) {
            boolean any = false;
            for (int i = 0; i < b.players.size() && i < b.teamNums.size(); i++) {
                if (b.teamNums.get(i).intValue() == t.intValue() && !b.deadSquads.contains(Integer.valueOf(i))) {
                    any = true;
                    break;
                }
            }
            if (any) {
                alive.add(t);
            }
        }
        return alive.size() == 1 ? alive.get(0).intValue() : -1;
    }

    private static void applyPvpWagerRewards(PvpBattle b, int playerNum) {
        if (b.battleType < 4 || b.battleType > 8 || playerNum < 0 || playerNum >= b.players.size()) {
            return;
        }
        pvpEnsureBattleArrays(b, b.players.size());
        if (b.rewardsApplied[playerNum]) {
            return;
        }
        int[] wager = pvpWagerInfo(b.wagerId);
        if (wager == null) {
            return;
        }
        int winnerTeam = pvpWinnerTeam(b);
        int team = playerNum < b.teamNums.size() ? b.teamNums.get(playerNum).intValue() : 0;
        int res = winnerTeam < 0 ? 0 : (team == winnerTeam ? 1 : -1);
        int bet = wager[1];
        int prize = wager[2];
        int wagerExp = wager[3];
        ProfileData d = b.players.get(playerNum);
        bindProfile(d);
        try {
            int moneyDelta = res == 1 ? prize : (res == -1 ? -bet : 0);
            int exp = res == 1 ? wagerExp : 0;
            int ratingDelta = res == 1 ? PVP_RATING_WIN : (res == -1 ? PVP_RATING_LOSE : 0);
            boolean leveledUp = exp > 0 && applyExperienceLikeClient(exp);
            pMoney = Math.max(0, pMoney + moneyDelta + (leveledUp ? LEVEL_UP_MONEY_REWARD : 0));
            pRating = Math.max(0, pRating + ratingDelta);
            b.rewardsApplied[playerNum] = true;
            saveProfile();
            log("     OnlineBattleRewards: profile=" + d.id + " (" + pName + ") battle=" + b.battleId
                    + " kind=pvp-wager#" + b.wagerId + " type=" + b.battleType + " team=" + team
                    + " winnerTeam=" + winnerTeam + " result=" + res + " moneyDelta=" + moneyDelta
                    + " exp=" + exp + " ratingDelta=" + ratingDelta + " leveledUp=" + leveledUp
                    + " moneyNow=" + pMoney + " ratingNow=" + pRating);
        } finally {
            unbindProfile();
        }
    }

    private static void onPvpDisconnect(PvpConn conn) {
        synchronized (STATE_LOCK) {
            if (gShuttingDown) {
                conn.battle = null;
                conn.playerNum = -1;
                return;
            }
            PvpBattle b = conn.battle;
            log("PVP " + conn.peer + " disconnected (battle=" + (b != null ? b.battleId : "-") + ", playerNum=" + conn.playerNum + ")");
            if (b == null) {
                conn.profile = null;
                return;
            }
            int who = conn.playerNum;
            if (b.started && who >= 0 && who < b.players.size()) {
                boolean surrendered = who < b.surrender.length && b.surrender[who];
                boolean pvpBattle = (b.battleType == 3 || (b.battleType >= 4 && b.battleType <= 8));
                if (pvpBattle) {
                    if (b.battleType >= 4 && b.battleType <= 8) {
                        log("PVP battle " + b.battleId + ": playerNum=" + who + " disconnected (wager=" + b.wagerId
                                + ", deadSquads=" + b.deadSquads + ", forcedWinnerTeam=" + b.forcedWinnerTeam
                                + ", surrendered=" + surrendered + ") -> pvp result");
                        applyPvpWagerRewards(b, who);
                    } else {
                        log("PVP battle " + b.battleId + ": playerNum=" + who + " disconnected (FRIEND_PVP, no rewards)");
                    }
                } else if (!surrendered) {
                    if (pvpAllHumansDead(b)) {
                        log("PVP battle " + b.battleId + ": playerNum=" + who + " — all human squads dead (defeat), no rewards");
                    } else if (pvpAnyEnemyDead(b)) {
                        log("PVP battle " + b.battleId + ": playerNum=" + who + " — victory (deadSquads=" + b.deadSquads + ")");
                        applyBattleRewardsOnline(b, who);
                    } else {
                        log("PVP battle " + b.battleId + ": playerNum=" + who + " left without progress, no rewards");
                    }
                } else {
                    log("PVP battle " + b.battleId + ": playerNum=" + who + " surrendered/dropped, no rewards");
                }
            } else if (!b.started) {
                // Хост отменил/закрыл до старта — убираем бой, очереди и отложенные приглашения.
                gPvpPartnerQueue.remove(b);
                gPvpWagerQueue.remove(b);
                gPvpBattles.remove(Integer.valueOf(b.battleId));
                if (b.battleType >= 4 && b.battleType <= 8) {
                    for (int i = 0; i < b.conns.size(); i++) {
                        PvpConn c = b.conns.get(i);
                        if (c != null && c != conn && !c.closed) {
                            pvpSendBattleCreationFailure(c, b, b.players.get(i).id, 6); // CANCELED
                        }
                    }
                }
            }
            if (who >= 0 && who < b.conns.size()) {
                b.conns.set(who, null);
            }
            boolean any = false;
            for (PvpConn c : b.conns) {
                if (c != null && !c.closed) {
                    any = true;
                }
            }
            if (!any) {
                gPvpBattles.remove(Integer.valueOf(b.battleId));
            }
            conn.battle = null;
            conn.playerNum = -1;
        }
    }

    private static void log(String msg) {
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
        String line = ts + " " + msg;
        System.out.println(line);
        System.out.flush();
        PrintWriter w = logWriter;
        if (w != null) {
            synchronized (w) {
                w.println(line);
                w.flush();
            }
        }
    }
}
