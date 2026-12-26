// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide;

import net.runelite.client.plugins.PluginManager;
import com.b0atyguide.path.RouteWatch;
import com.b0atyguide.path.RouteColour;
import com.b0atyguide.path.QuickRoute;
import com.b0atyguide.path.ShortestPathBridge;
import com.b0atyguide.path.AutomaticShortestPath;

import net.runelite.client.events.PluginMessage;

import net.runelite.client.eventbus.EventBus;

import com.b0atyguide.bank.AmountBox;
import com.b0atyguide.bank.BankButtonOverlay;
import com.b0atyguide.bank.BankHelper;
import com.b0atyguide.bank.GuideBankTags;
import com.b0atyguide.bank.SetupReminder;
import com.b0atyguide.bank.ShopOverlay;
import com.b0atyguide.bank.WithdrawOverlay;
import com.b0atyguide.bank.WithdrawTracker;
import com.b0atyguide.data.Completion;
import com.b0atyguide.data.Guide;
import com.b0atyguide.data.GuideLoader;
import com.b0atyguide.data.ItemRef;
import com.b0atyguide.data.Section;
import com.b0atyguide.data.QuestHelperSteps;
import com.b0atyguide.progress.HeldItems;
import java.awt.Color;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.coords.WorldPoint;
import com.b0atyguide.overlay.HouseRooms;
import com.b0atyguide.overlay.GroundItemTracker;
import net.runelite.api.events.ItemSpawned;
import net.runelite.api.events.ItemDespawned;
import net.runelite.api.Item;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import com.b0atyguide.progress.QuestObservations;
import net.runelite.client.util.Text;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.ChatMessageType;
import com.b0atyguide.data.SetupPart;
import com.b0atyguide.data.Step;
import com.b0atyguide.data.Tag;
import com.b0atyguide.overlay.ApproachTracker;
import com.b0atyguide.overlay.BankTracker;
import com.b0atyguide.overlay.CurrentStepOverlay;
import com.b0atyguide.overlay.DialogueHighlighter;
import com.b0atyguide.overlay.HighlightOverlay;
import com.b0atyguide.overlay.InterfaceOverlay;
import com.b0atyguide.overlay.MinimapOverlay;
import com.b0atyguide.overlay.PathOverlay;
import com.b0atyguide.overlay.GuideIcon;
import com.b0atyguide.overlay.SceneTracker;
import com.b0atyguide.overlay.SearchedObjects;
import com.b0atyguide.overlay.FairyRingOverlay;
import com.b0atyguide.overlay.MinigameOverlay;
import com.b0atyguide.overlay.SpellOverlay;
import com.b0atyguide.overlay.WorldMapMarker;
import com.b0atyguide.path.PathTracker;
import com.b0atyguide.path.RealPoint;
import com.b0atyguide.plan.FindPlace;
import com.b0atyguide.plan.KeepOverlay;
import com.b0atyguide.plan.Planner;
import com.b0atyguide.progress.AutoTick;
import com.b0atyguide.progress.BuyProgress;
import com.b0atyguide.progress.CourseProgress;
import com.b0atyguide.progress.DoneProgress;
import com.b0atyguide.data.DoneWhen;
import com.b0atyguide.progress.InventoryActionProgress;
import com.b0atyguide.progress.ItemGoalProgress;
import com.b0atyguide.progress.Progress;
import com.b0atyguide.progress.SetupProgress;
import com.b0atyguide.progress.QuestProgress;
import com.b0atyguide.progress.QuestSideTasks;
import com.b0atyguide.progress.RewardWatch;
import com.b0atyguide.progress.Tips;
import com.b0atyguide.ui.GuidePanel;
import com.b0atyguide.ui.SectionImages;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.TileObject;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.events.DecorativeObjectDespawned;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.NPC;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.VarClientIntChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.ProfileChanged;
import javax.swing.SwingUtilities;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.plugins.slayer.SlayerPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;

/** Follows the B0aty HCIM Guide V3 in game. */
@Slf4j
@PluginDependency(BankTagsPlugin.class)
@PluginDependency(SlayerPlugin.class)
@PluginDescriptor(
	name = "Pingu's B0aty HCIM Guide v3",
	description = "Follow the B0aty HCIM Guide V3 in game, synced from the OSRS Wiki. "
		+ "This version by Dev Pingu, original plugin by Previn",
	tags = {"ironman", "hcim", "guide", "quest", "skilling", "route", "b0aty", "checklist"}
)
public class PingusHcimGuidePlugin extends Plugin
{
	/** The same as in build.gradle: it is on every bug report. */
	static final String VERSION = "1.1.4";
	private static final String PROGRESS_KEY = "progress";
	private static final String BUYING_KEY = "bought";
	private static final String MANUAL_KEY = "manualProgress";
	private static final String HIGHLIGHT_MIGRATED_KEY = "highlightColorMigrated";
	private static final String QUEST_MEMORY_KEY = "questMemory";
	private static final String SETUP_KEY = "setupDone";

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private PingusHcimGuideConfig config;

	@Inject
	private Gson gson;

	@Inject
	private QuestProgress questProgress;

	@Inject
	private SectionImages sectionImages;

	@Inject
	private SceneTracker sceneTracker;

	@Inject
	private SearchedObjects searchedObjects;

	@Inject
	private MinimapOverlay minimapOverlay;

	@Inject
	private PathOverlay pathOverlay;

	@Inject
	private SpellOverlay spellOverlay;

	@Inject
	private MinigameOverlay minigameOverlay;

	@Inject
	private FairyRingOverlay fairyRingOverlay;

	@Inject
	private QuickRoute quickRoute;

	@Inject
	private PathTracker pathTracker;

	@Inject
	private EventBus eventBus;

	@Inject
	private ApproachTracker approachTracker;

	@Inject
	private BankTracker bankTracker;

	@Inject
	private WorldMapMarker worldMapMarker;

	@Inject
	private DialogueHighlighter dialogueHighlighter;

	@Inject
	private GroundItemTracker groundItems;

	@Inject
	private ShopOverlay shopOverlay;

	@Inject
	private InterfaceOverlay interfaceOverlay;

	@Inject
	private SetupReminder setupReminder;

	@Inject
	private Planner planner;

	@Inject
	private KeepOverlay keepOverlay;

	private volatile boolean placeAsked;
	/** What finding the place ticked, until it is taken back or another account logs in. */
	private Set<String> placeTicked = Collections.emptySet();
	private String paceShown = "";

	private QuestHelperSteps.Instruction lastInstruction;
	private Integer resolvedPanel;
	private final AutomaticShortestPath automaticRoutes = new AutomaticShortestPath();

	private volatile WorldPoint playerAt;

	private volatile Step currentStep;

	private static final int ARRIVAL_TILES = 10;

	@Inject
	private GuideBankTags bankTags;

	@Inject
	private WithdrawTracker withdrawTracker;

	@Inject
	private WithdrawOverlay withdrawOverlay;

	@Inject
	private BankHelper bankHelper;

	@Inject
	private BankButtonOverlay bankButtonOverlay;

	@Inject
	private SetupProgress setupProgress;

	@Inject
	private HighlightOverlay highlightOverlay;

	@Inject
	private CurrentStepOverlay currentStepOverlay;

	private GuidePanel panel;
	private NavigationButton navButton;
	private Guide guide;
	@Inject
	private InventoryActionProgress actionProgress;

	@Inject
	private ItemGoalProgress itemGoalProgress;

	@Inject
	private BuyProgress buyProgress;

	@Inject
	private AmountBox amountBox;

	@Inject
	private RewardWatch rewardWatch;

	@Inject
	private DoneProgress doneProgress;

	@Inject
	private HouseRooms houseRooms;

	@Inject
	private RouteWatch routeWatch;

	@Inject
	private RouteColour routeColour;

	@Inject
	private CourseProgress courseProgress;

	@Inject
	private PluginManager pluginManager;

	private final Set<Integer> hit = new HashSet<>();
	private boolean inHouse;

	private volatile Progress progress = new Progress();
	private volatile String progressProfile;
	/** Something besides the bag that decides what is coming up: a level, or a setting. */
	private volatile boolean levelsChanged = true;

	private final QuestObservations observations = new QuestObservations();
	private volatile boolean progressReady;

	private String questStatusFor;
	private boolean questCheckPending;

	@Provides
	PingusHcimGuideConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PingusHcimGuideConfig.class);
	}

	private void replaceOldHighlightColour()
	{
		if (configManager.getConfiguration(PingusHcimGuideConfig.GROUP, HIGHLIGHT_MIGRATED_KEY) != null)
		{
			return;
		}
		if (PingusHcimGuideConfig.OLD_HIGHLIGHT_COLOR.equals(config.highlightColor()))
		{
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, "highlightColor", Color.CYAN);
		}
		configManager.setConfiguration(PingusHcimGuideConfig.GROUP, HIGHLIGHT_MIGRATED_KEY, true);
	}

	@Override
	protected void startUp() throws Exception
	{
		guide = new GuideLoader(gson).loadBundled();
		// INFO, not DEBUG: this plugin's entire job is loading a data file, so "which revision, how many steps" is
		// the first thing anyone diagnosing it needs, and it is one line per session.
		log.info("loaded guide revid {} ({} sections, {} steps, hash {})",
			guide.getSourceRevid(), guide.getSections().size(),
			guide.getStepCount(), guide.getContentHash());

		sectionImages.setExpectedHashes(guide::imageHashFor);
		planner.setGuide(guide);
		replaceOldHighlightColour();
		loadProgress();

		panel = injector.getInstance(GuidePanel.class);
		panel.setShortestPathAction(this::routeWithShortestPath);
		panel.setPlanActions(this::askPlace, this::takePlace, this::undoPlace, this::copyReport);
		panel.init(guide, progress, this::onStepToggled, this::onStepSelected,
			this::onSectionToggled, config::fontSize, config::collapseCompleted,
			sectionImages, config::loadSetupImages,
			config::showFeatures, this::onFeaturesDismissed);

		// One 56x56 asset, resized per use: the sidebar wants a small square, the world map wants something
		// larger.
		final BufferedImage icon = ImageUtil.resizeImage(
			ImageUtil.loadImageResource(PingusHcimGuidePlugin.class, GuideIcon.RESOURCE),
			GuideIcon.SIDEBAR, GuideIcon.SIDEBAR);
		navButton = NavigationButton.builder()
			.tooltip("Pingu's B0aty HCIM Guide v3")
			.icon(icon)
			.priority(6)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(highlightOverlay);
		currentStepOverlay.setGuide(guide);
		dialogueHighlighter.setGuide(guide);
		overlayManager.add(currentStepOverlay);
		overlayManager.add(minimapOverlay);
		overlayManager.add(pathOverlay);
		overlayManager.add(withdrawOverlay);
		overlayManager.add(bankButtonOverlay);
		overlayManager.add(spellOverlay);
		overlayManager.add(minigameOverlay);
		overlayManager.add(fairyRingOverlay);
		overlayManager.add(shopOverlay);
		overlayManager.add(interfaceOverlay);
		overlayManager.add(keepOverlay);
		if (config.registerBankTags())
		{
			bankTags.register(guide);
		}

		selectCurrentStep();
	}

	@Override
	protected void shutDown()
	{
		progressReady = false;
		currentStep = null;
		lastInstruction = null;
		playerAt = null;
		questCheckPending = false;
		// startUp() can fail part way -- a bad guide.json throws before the nav button exists -- and RuneLite
		// calls shutDown() regardless.
		overlayManager.remove(highlightOverlay);
		overlayManager.remove(currentStepOverlay);
		currentStepOverlay.setGuide(null);
		dialogueHighlighter.setGuide(null);
		overlayManager.remove(minimapOverlay);
		overlayManager.remove(pathOverlay);
		overlayManager.remove(withdrawOverlay);
		overlayManager.remove(bankButtonOverlay);
		overlayManager.remove(spellOverlay);
		overlayManager.remove(minigameOverlay);
		overlayManager.remove(fairyRingOverlay);
		overlayManager.remove(shopOverlay);
		overlayManager.remove(interfaceOverlay);
		overlayManager.remove(keepOverlay);
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		placeAsked = false;
		placeTicked = Collections.emptySet();
		paceShown = "";
		clientThread.invokeLater(() ->
		{
			// Unless it has been started again since.
			if (guide != null) { return; }
			planner.load(null);
			planner.setGuide(null);
		});
		releaseTrackers();
		if (panel != null)
		{
			panel.deinit();
		}
		panel = null;
		guide = null;
	}

	// --- progress ----------------------------------------------------------

	private synchronized void loadProgress()
	{
		final String account = client.getGameState() == GameState.LOGGED_IN ? configManager.getRSProfileKey() : null;
		// A hop/reconnect or UI-profile change is not an account change.
		if (account != null && account.equals(progressProfile))
		{
			progressReady = true;
			return;
		}
		automaticRoutes.reset();
		progressProfile = account;
		progressReady = progressProfile != null;
		final Map<String, String> memory = readQuestMemory(progressProfile);
		clientThread.invokeLater(() -> observations.load(memory));
		final Set<String> setUp = progressProfile == null ? Collections.emptySet()
			: parseIds(configManager.getConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, SETUP_KEY));
		clientThread.invokeLater(() -> setupProgress.load(setUp));
		final String bought = progressProfile == null ? null
			: configManager.getConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, BUYING_KEY);
		clientThread.invokeLater(() -> buyProgress.load(bought));
		clientThread.invokeLater(() -> planner.load(account));
		placeTicked = Collections.emptySet();
		if (!progressReady)
		{
			progress = new Progress(Collections.emptySet(), Collections.emptySet());
			return;
		}
		String stored = configManager.getConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, PROGRESS_KEY);
		String manual = configManager.getConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, MANUAL_KEY);
		// A legacy save has no account identity.
		String claimed = configManager.getConfiguration(PingusHcimGuideConfig.GROUP, "legacyProgressAccount");
		if (shouldImportLegacy(stored, manual, claimed))
		{
			stored = config.progress();
			manual = config.manualProgress();
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, PROGRESS_KEY,
				stored == null ? "" : stored);
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, MANUAL_KEY,
				manual == null ? "" : manual);
		}
		if (claimed == null)
		{
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, "legacyProgressAccount", progressProfile);
		}
		progress = new Progress(parseIds(stored), parseIds(manual));

		final int migrated = progress.applyMigrations(guide.getMigrations());
		final int pruned = progress.prune(guide);
		if (migrated > 0 || pruned > 0)
		{
			log.debug("progress: {} step(s) migrated, {} dropped", migrated, pruned);
			saveProgress();
		}
	}

	static boolean shouldImportLegacy(String stored, String manual, String claimed)
	{
		// Empty strings are intentional saved progress, not a missing save.
		return stored == null && manual == null && claimed == null;
	}

	private static Set<String> parseIds(String stored)
	{
		final Set<String> ids = new LinkedHashSet<>();
		if (stored != null && !stored.isEmpty())
		{
			ids.addAll(Arrays.asList(stored.split(",")));
			ids.remove("");
		}
		return ids;
	}

	private Map<String, String> readQuestMemory(String account)
	{
		if (account == null)
		{
			return Collections.emptyMap();
		}
		final String stored = configManager.getConfiguration(PingusHcimGuideConfig.GROUP, account, QUEST_MEMORY_KEY);
		if (stored == null || stored.isEmpty())
		{
			return Collections.emptyMap();
		}
		try
		{
			final Map<String, String> parsed = gson.fromJson(stored,
				new com.google.gson.reflect.TypeToken<Map<String, String>>() { }.getType());
			return parsed == null ? Collections.emptyMap() : parsed;
		}
		catch (com.google.gson.JsonParseException e)
		{
			log.warn("discarding unreadable quest memory for this account", e);
			return Collections.emptyMap();
		}
	}

	private void saveQuestMemory()
	{
		final String account = progressProfile;
		if (!observations.isDirty() || !progressReady || account == null
			|| !account.equals(configManager.getRSProfileKey()))
		{
			return;
		}
		configManager.setConfiguration(PingusHcimGuideConfig.GROUP, account, QUEST_MEMORY_KEY,
			gson.toJson(observations.snapshot()));
	}

	private synchronized void saveProgress()
	{
		// Account key is stable across routine config saves.
		if (!progressReady || progressProfile == null
			|| !progressProfile.equals(configManager.getRSProfileKey()))
		{
			return;
		}
		configManager.setConfiguration(
			PingusHcimGuideConfig.GROUP, progressProfile, PROGRESS_KEY, String.join(",", progress.completedIds()));
		configManager.setConfiguration(
			PingusHcimGuideConfig.GROUP, progressProfile, MANUAL_KEY, String.join(",", progress.manualIds()));
	}

	private void askPlace()
	{
		if (progressReady) { placeAsked = true; }
		else if (panel != null) { panel.showPlaceProblem("Log in first, so your quests and levels can be read."); }
	}

	private synchronized void takePlace(Collection<Step> steps)
	{
		if (!progressReady) { return; }
		final List<String> ids = new ArrayList<>();
		for (Step step : steps) { ids.add(step.getId()); }
		placeTicked = progress.completeAll(ids);
		saveProgress();
		selectCurrentStep();
		if (panel != null) { panel.showPlaceTaken(placeTicked.size()); }
	}

	private synchronized void undoPlace()
	{
		if (!progressReady) { return; }
		progress.takeBack(placeTicked);
		placeTicked = Collections.emptySet();
		saveProgress();
		selectCurrentStep();
	}

	/** From the game tick only: asking for a quest's state runs a client script. */
	private void findPlace()
	{
		if (!placeAsked) { return; }
		placeAsked = false;
		if (panel == null) { return; }
		final Map<Quest, Boolean> finished = new EnumMap<>(Quest.class);
		final FindPlace.Place place = FindPlace.of(guide, step -> step.getQuestFinish().isEmpty()
			? step.getCompletion().isSatisfiedBy(client::getVarpValue, client::getVarbitValue, this::realLevel)
			: step.getQuestFinish().stream().map(this::questFor).allMatch(quest -> quest != null
				&& finished.computeIfAbsent(quest, one -> one.getState(client) == QuestState.FINISHED)));
		if (place == null)
		{
			panel.showPlaceProblem("Too little is done on this account to tell, so the start of the guide is your place.");
		}
		else if (place.getBefore().stream().allMatch(step -> progress.isComplete(step.getId())))
		{
			panel.showPlaceProblem("You are up to date: everything before " + place.getSection().getDisplayLabel() + " is ticked.");
		}
		else { panel.showPlace(place); }
	}

	/** What the panel says besides the steps: what is coming up, and the time. */
	private void refreshPlan()
	{
		final Section section = progress.sectionOf(guide, currentStep);
		final boolean different = planner.tick(currentStep, section, atBank());
		if (panel == null) { return; }
		if (different || levelsChanged)
		{
			levelsChanged = false;
			panel.showComing(planner.coming(this::realLevel), planner.isBankKnown(), config.lookAheadBanks());
		}
		final String[] pace = config.showPace() ? planner.pace(progress, section) : new String[]{"", ""};
		if (pace[0].equals(paceShown)) { return; }
		paceShown = pace[0];
		panel.showPace(pace[0], pace[1]);
	}

	/** All there is to know about a step that goes wrong, without who is playing. */
	private void copyReport()
	{
		clientThread.invokeLater(() ->
		{
			final Step step = currentStep;
			final GuidePanel shown = panel;
			if (guide == null || step == null || shown == null) { return; }
			final Section section = progress.sectionOf(guide, step);
			final QuestHelperSteps.Instruction instruction = lastInstruction;
			final List<String> lines = new ArrayList<>();
			lines.add("Pingu's B0aty HCIM Guide v3 " + VERSION + ", guide " + guide.getSourceRevid() + " " + guide.getContentHash());
			lines.add((section == null ? "" : section.getDisplayLabel() + ", ") + "step " + step.getId() + ": " + step.getText());
			lines.add("Standing at " + places(playerAt == null ? Collections.emptyList() : Collections.singletonList(playerAt)));
			lines.add("Looking for " + (sceneTracker.getWantedNames().isEmpty() ? "nothing" : String.join(", ", sceneTracker.getWantedNames()))
				+ " " + sceneTracker.getWantedIds() + " at " + places(sceneTracker.getWantedAt()));
			lines.add("Marked: " + sceneTracker.getNpcs().size() + " people or monsters, " + sceneTracker.getObjects().size() + " objects");
			if (instruction != null) { lines.add("Quest step: " + instruction.getText()); }
			final QuestHelperSteps helper = guide.questHelperFor(step);
			final QuestHelperSteps.Var var = helper == null ? null : helper.getVar();
			if (var != null)
			{
				lines.add("Quest stage: " + (var.isVarbit() ? "varbit " + var.getId() + " = " + client.getVarbitValue(var.getId())
					: "varp " + var.getId() + " = " + client.getVarpValue(var.getId())));
			}
			final List<String> missing = new ArrayList<>();
			for (ItemRef item : withdrawTracker.getMissing()) { missing.add(item.getName()); }
			if (!missing.isEmpty()) { lines.add("Missing: " + String.join(", ", missing)); }
			lines.add("What went wrong: ");
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(String.join("\n", lines)), null);
			shown.showRouteStatus("Copied. Paste it where you report the bug, and say what went wrong.");
		});
	}

	private static String places(List<WorldPoint> places)
	{
		final List<String> said = new ArrayList<>();
		for (WorldPoint at : places) { said.add(at.getX() + ", " + at.getY() + ", " + at.getPlane()); }
		return said.isEmpty() ? "no known place" : String.join(" or ", said);
	}

	private synchronized void onSectionToggled(Section section, boolean complete)
	{
		if (!progressReady) { return; }
		if (progress.setSectionComplete(section, complete))
		{
			saveProgress();
		}
		selectCurrentStep();
	}

	private synchronized void onStepToggled(Step step, boolean complete)
	{
		if (!progressReady) { return; }
		progress.setComplete(step.getId(), complete);
		saveProgress();
		selectCurrentStep();
	}

	private void onFeaturesDismissed(boolean show)
	{
		configManager.setConfiguration(
			PingusHcimGuideConfig.GROUP, "showFeatures", Boolean.toString(show));
	}

	private void routeWithShortestPath()
	{
		final Step requested = currentStep;
		clientThread.invokeLater(() ->
		{
			if (!progressReady || requested == null || currentStep != requested
				|| client.getGameState() != GameState.LOGGED_IN || panel == null)
			{
				return;
			}
			final QuestHelperSteps.Instruction instruction = instructionFor(requested);
			final PluginMessage message = ShortestPathBridge.messageFor(requested, instruction);
			if (message != null)
			{
				automaticRoutes.remember(requested, instruction, message);
				eventBus.post(message);
				panel.showRouteStatus("Destination sent. Enable the Shortest Path plugin to display its route.");
			}
			else
			{
				panel.showRouteStatus("This step has no single resolved destination.");
			}
		});
	}

	private boolean questWaits(Step step)
	{
		return !QuestProgress.questLeads(guide, step, client::getVarbitValue,
			client::getVarpValue, withdrawTracker.carried());
	}

	private void updateAutomaticRoute()
	{
		// Auto-completion can queue a new selection during this tick.
		if (sceneTracker.getStep() != currentStep) { return; }
		final PluginMessage message = automaticRoutes.next(config.alwaysUseShortestPath(),
			currentStep, sceneTracker.getInstruction());
		if (message != null) { eventBus.post(message); }
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		routeWatch.onMessage(message);
		routeColour.onMessage(message);
		quickRoute.onMessage(message);
	}

	private void colourRoutes()
	{
		final boolean wanted = config.colourShortestPath() && shortestPathOn();
		final PluginMessage message = routeColour.tick(wanted ? config.highlightColor() : null, ownRouteColours());
		if (message != null) { eventBus.post(message); }
	}

	private Map<String, Color> ownRouteColours()
	{
		final Map<String, Color> own = new HashMap<>();
		for (String key : new String[]{"colourPath", "colourPathCalculating", "colourBankPickupHighlight"})
		{
			final Color colour = configManager.getConfiguration("shortestpath", key, Color.class);
			if (colour != null) { own.put(key, colour); }
		}
		return own;
	}

	private void watchRoutes()
	{
		final Step step = currentStep;
		if (step == null || sceneTracker.getStep() != step) { return; }
		final Set<WorldPoint> places = new HashSet<>(WorldMapMarker.locate(step, sceneTracker.getInstruction()));
		if (step.getArrivesAt() != null) { places.add(step.getArrivesAt()); }
		final Integer finish = configManager.getConfiguration("shortestpath", "finishDistance", Integer.class);
		final PluginMessage message = routeWatch.tick(shortestPathOn(),
			config.showPath(), places, playerAt, finish == null ? 5 : finish,
			approachTracker.getApproach() != null && pathTracker.getPath().size() >= 2 && !quickRoute.isLeading());
		if (message != null) { eventBus.post(message); }
	}

	private void askQuickestRoute()
	{
		final Step step = currentStep;
		if (step == null || sceneTracker.getStep() != step) { return; }
		final Set<WorldPoint> places = new HashSet<>();
		if (QuickRoute.mayChoose(step))
		{
			places.addAll(WorldMapMarker.locate(step, sceneTracker.getInstruction()));
			if (step.getArrivesAt() != null) { places.add(step.getArrivesAt()); }
			if (places.isEmpty()) { places.addAll(step.getDoneWhenPlaces()); }
		}
		final PluginMessage message = quickRoute.tick(config.quickestRoute() && config.showPath() && shortestPathOn(),
			places, routeWatch.getTarget(), playerAt, withdrawTracker.carried().keySet().hashCode() + "");
		if (message != null) { eventBus.post(message); }
	}

	private boolean shortestPathOn()
	{
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if ("shortestpath.ShortestPathPlugin".equals(plugin.getClass().getName()))
			{
				return pluginManager.isPluginActive(plugin);
			}
		}
		return false;
	}

	/** Also works when Shortest Path is installed/enabled after this plugin. */
	@Subscribe
	public void onPluginChanged(PluginChanged event)
	{
		if (event.isLoaded() && "shortestpath.ShortestPathPlugin".equals(event.getPlugin().getClass().getName()))
		{
			clientThread.invokeLater(automaticRoutes::reset);
		}
	}

	private void onStepSelected(Step step)
	{
		if (!progressReady) { return; }
		currentStep = step;
		withdrawTracker.update(guide, step);
		final Guide selectedGuide = guide;
		clientThread.invokeLater(() ->
		{
			if (!progressReady || guide == null || guide != selectedGuide || currentStep != step
				|| client.getGameState() != GameState.LOGGED_IN)
			{
				return;
			}
			lastInstruction = instructionFor(step);
			sceneTracker.setStep(step, labelFor(step), lastInstruction);
			groundItems.setStep(step, lastInstruction);
			worldMapMarker.setStep(step, lastInstruction);
			pathTracker.clear();
		});
	}

	private static boolean childShows(Widget parent, String wanted)
	{
		final Widget[] children = parent.getStaticChildren();
		if (children == null)
		{
			return false;
		}
		for (Widget child : children)
		{
			if (child == null || child.isHidden())
			{
				continue;
			}
			final String showing = child.getText();
			if (showing != null && showing.contains(wanted))
			{
				return true;
			}
		}
		return false;
	}

	private QuestHelperSteps.Instruction instructionFor(Step step)
	{
		if (step != null && step.getJourney() != null)
		{
			resolvedPanel = null;
			return step.getJourney().now(playerAt, withdrawTracker.carried(), progressVars);
		}
		final QuestHelperSteps.Instruction obstacle = config.highlightCourses()
			? courseProgress.next(guide, step, playerAt) : null;
		if (obstacle != null)
		{
			resolvedPanel = null;
			return obstacle;
		}
		return config.showQuestSteps() ? resolveInstruction(step) : null;
	}

	private final QuestHelperSteps.Vars progressVars = new QuestHelperSteps.Vars()
	{
		@Override
		public int varbit(int id) { return client.getVarbitValue(id); }

		@Override
		public int varplayer(int id) { return client.getVarpValue(id); }
	};

	private QuestHelperSteps.Instruction resolveInstruction(Step step)
	{
		resolvedPanel = null;
		if (step == null || guide == null
			|| QuestProgress.explicitGoalSatisfied(guide, step, client::getVarbitValue,
				client::getVarpValue, withdrawTracker.carried())
			|| (!step.isQuestStep() && questWaits(step)))
		{
			return null;
		}
		// Only where the step is the quest, or is nested inside one.
		final String key = step.isQuestStep()
			? step.getQuestHelper() : step.getQuestContext();
		final QuestHelperSteps helper = key == null ? null : guide.getQuestHelpers().get(key);
		final QuestHelperSteps.Var var = helper == null ? null : helper.getVar();

		// "Catch Orange Salamander while passing" on the way through Spirits of the Elid is the diary's.
		QuestHelperSteps.Instruction instruction = step.isDiaryErrand() ? guide.diaryTaskFor(step) : null;
		if (instruction == null && var != null)
		{
			instruction = helper.at(var.isVarbit()
				? client.getVarbitValue(var.getId())
				: client.getVarpValue(var.getId()));
		}
		if (instruction == null)
		{
			// A diary task has no progress value -- it is done or it is not -- so Quest Helper's step for it
			// stands until the bit is set, and setting that bit is already what ticks the guide's step off.
			instruction = guide.diaryTaskFor(step);
		}
		if (instruction == null)
		{
			return null;
		}

		// Where the player is standing and what they are carrying decide between a conditional's branches,
		// wherever Quest Helper's own condition was a zone, an item, or both.
		final SceneTracker.PresenceCheck presence = sceneTracker.conditionCheck();
		final QuestHelperSteps.Vars vars = new QuestHelperSteps.Vars()
			{
				@Override
				public int varbit(int id)
				{
					return client.getVarbitValue(id);
				}

				@Override
				public int varplayer(int id)
				{
					return client.getVarpValue(id);
				}

				@Override
				public String strongest()
				{
					return QuestHelperSteps.strongest(client.getRealSkillLevel(Skill.ATTACK),
						client.getRealSkillLevel(Skill.STRENGTH), client.getRealSkillLevel(Skill.RANGED),
						client.getRealSkillLevel(Skill.MAGIC));
				}

				@Override
				public boolean here(String kind, List<Integer> ids,
					List<List<Integer>> zone)
				{
					return presence.isPresent(kind, ids, zone);
				}

				@Override
				public boolean interfaceOpen(int id)
				{
					final Widget widget = client.getWidget(id);
					return widget != null && !widget.isHidden();
				}

				/**
				 * Quest Helper's WidgetTextRequirement.checkWidget, followed exactly: the named widget, then the
				 * named child of it if one was given, and a "contains" test against each wanted string.
				 */
				@Override
				public boolean widgetShows(QuestHelperSteps.Shown shown)
				{
					Widget widget = client.getWidget(shown.getGroup(), shown.getChild());
					if (widget == null)
					{
						return false;
					}
					if (shown.getIndex() != null)
					{
						widget = widget.getChild(shown.getIndex());
					}
					if (widget == null || widget.isHidden())
					{
						return false;
					}
					if (shown.getModel() != null) { return widget.getModelId() == shown.getModel(); }
					if (shown.getSprite() != null) { return widget.getSpriteId() == shown.getSprite(); }
					for (String wanted : shown.getText())
					{
						if (wanted == null)
						{
							continue;
						}
						final String showing = widget.getText();
						if (showing != null && showing.contains(wanted))
						{
							return true;
						}
						if (shown.isChildren() && childShows(widget, wanted))
						{
							return true;
						}
					}
					return false;
				}

				@Override
				public boolean remembered(String memoryKey, String value, boolean persistent)
				{
					return observations.remembered(memoryKey, value, persistent);
				}

				@Override
				public boolean npc(String how, List<Integer> ids, List<List<Integer>> zone)
				{
					return presence.isNpc(how, ids, zone);
				}

				@Override
				public boolean inInstance() { return client.getTopLevelWorldView().isInstance(); }

				@Override
				public int level(String skill, String by)
				{
					final int real = client.getRealSkillLevel(Skill.valueOf(skill));
					final int now = client.getBoostedSkillLevel(Skill.valueOf(skill));
					return "now".equals(by) ? now : "best".equals(by) ? Math.max(now, real) : real;
				}

				@Override
				public int weight() { return client.getWeight(); }

				@Override
				public int worn(int itemId)
				{
					final ItemContainer worn = client.getItemContainer(InventoryID.WORN);
					return worn == null ? 0 : worn.count(itemId);
				}

				@Override
				public boolean dialogSeen(QuestHelperSteps.Dialog dialog)
				{
					return observations.dialogSeen(dialog);
				}

				/** ItemRequirement.alsoCheckBank: the bank as last seen, which the game forgets once it is shut. */
				@Override
				public int banked(int itemId)
				{
					final ItemContainer bank = client.getItemContainer(InventoryID.BANK);
					return bank == null ? planner.banked(itemId) : bank.count(itemId);
				}
			};
		final Map<Integer, Integer> held = QuestProgress.guidanceInventory(step, withdrawTracker.carried());
		// Quest Helper re-checks its remembered conditions every tick, whether or not their branch is the one in
		// force, so the fact is on record by the time a later branch asks for it.
		observations.bind(key, helper);
		observations.observe(playerAt, held, vars);
		saveQuestMemory();
		resolvedPanel = instruction.confirmedPanel(playerAt, held, vars);
		if (resolvedPanel == null && var != null && step.getQuestDoneAt() != null
			&& (var.isVarbit() ? client.getVarbitValue(var.getId()) : client.getVarpValue(var.getId())) > step.getQuestDoneAt())
		{
			resolvedPanel = instruction.plainPanel(playerAt, held, vars);
		}
		return instruction.now(playerAt, held, vars);
	}

	private void refreshQuestInstruction()
	{
		final Step current = currentStep;
		if (current == null)
		{
			return;
		}
		final QuestHelperSteps.Instruction now = instructionFor(current);
		if (now == lastInstruction)
		{
			return;
		}
		lastInstruction = now;
		if (current.getJourney() != null && now != null) { log.info("step {}: {}", current.getId(), now.getText()); }
		// The instruction moving can change what is on the floor to look for, and where the map should be
		// pointing.
		groundItems.setStep(current, now);
		worldMapMarker.setStep(current, now);
		sceneTracker.setStep(current, labelFor(current), now);
		pathTracker.clear();
		// A root is only worth remembering while the guide is still asking about roots.
		searchedObjects.clear();
	}

	private String labelFor(Step step)
	{
		final Section section = progress.sectionOf(guide, step);
		return section == null ? null : section.getDisplayLabel();
	}

	private void selectCurrentStep()
	{
		if (guide == null || !progressReady)
		{
			return;
		}
		final Step current = progress.firstIncompleteStep(guide);
		currentStep = current;
		final Guide selectedGuide = guide;
		clientThread.invokeLater(() ->
		{
			// A later click or shutdown invalidates this queued selection.
			if (!progressReady || guide != selectedGuide || currentStep != current
				|| client.getGameState() != GameState.LOGGED_IN)
			{
				return;
			}
			lastInstruction = instructionFor(current);
			sceneTracker.setStep(current, labelFor(current), lastInstruction);
			groundItems.setStep(current, lastInstruction);
			worldMapMarker.setStep(current, lastInstruction);
			pathTracker.clear();
			searchedObjects.clear();
		});
		withdrawTracker.update(guide, current);
		setupReminder.onBankChanged(progress.sectionOf(guide, current));
		if (panel != null)
		{
			panel.refresh(current);
		}
	}

	// --- auto-ticking ------------------------------------------------------

	private void syncQuestCompletion()
	{
		if (!progressReady || !config.autoTickQuests() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		boolean changed = false;
		// A quest can occur in many guide steps. getState runs a client script, so ask once per quest in this
		// pass, not once per occurrence in the guide.
		final Map<Quest, QuestState> states = new EnumMap<>(Quest.class);
		final Predicate<String> finished = constant ->
		{
			final Quest quest = questFor(constant);
			return quest != null
				&& states.computeIfAbsent(quest, q -> q.getState(client)) == QuestState.FINISHED;
		};
		for (Section section : guide.getSections())
		{
			for (Step step : section.getSteps())
			{
				if (progress.isComplete(step.getId()))
				{
					continue;
				}
				if (QuestProgress.finishedByQuests(step, finished))
				{
					if (rewardUnused(step)) { continue; }
					progress.setComplete(step.getId(), true);
					changed = true;
					continue;
				}
				// The step has to BE the quest.
				final Tag tag = QuestProgress.canCompleteFromQuestState(step) ? step.getVerifiableQuest() : null;
				if (tag == null)
				{
					continue;
				}
				if (finished.test(tag.getConstant()))
				{
					progress.setComplete(step.getId(), true);
					changed = true;
				}
			}
		}

		if (changed)
		{
			saveProgress();
			selectCurrentStep();
		}
	}

	private void syncQuestProgress()
	{
		if (!progressReady || !config.autoTickQuestProgress() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		final Step current = progress.firstIncompleteStep(guide);
		// Which of Quest Helper's own steps is being shown right now, branches and all.
		resolveInstruction(current);
		if (current != null && current.getDoneWhen() != null)
		{
			// Checked by hand, because "the quest moved" is wrong for this one.
			questProgress.clear();
			return;
		}
		final Integer panelNow = resolvedPanel;
		if (questProgress.hasAdvanced(guide, current, client::getVarbitValue,
			client::getVarpValue, panelNow, withdrawTracker.carried()))
		{
			progress.setComplete(current.getId(), true);
			questProgress.clear();
			actionProgress.clear();
			itemGoalProgress.clear();
			saveProgress();
			selectCurrentStep();
			return;
		}
		questProgress.watch(guide, current, client::getVarbitValue, client::getVarpValue,
			panelNow);
	}

	private void syncSkillCompletion()
	{
		if (!progressReady || !config.autoTickSkills() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		if (AutoTick.completions(guide, progress, client::getVarpValue, client::getVarbitValue, this::realLevel,
			Completion.KIND_SKILL, this::rewardUnused) > 0)
		{
			saveProgress();
			selectCurrentStep();
		}
	}

	private int realLevel(String skillName)
	{
		try
		{
			return client.getRealSkillLevel(Skill.valueOf(skillName));
		}
		catch (IllegalArgumentException e)
		{
			log.debug("unknown skill {}", skillName);
			return 0;
		}
	}

	private void syncDiaryCompletion()
	{
		if (!progressReady || !config.autoTickDiaries() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		if (AutoTick.completions(guide, progress, client::getVarpValue, client::getVarbitValue, this::realLevel,
			Completion.KIND_DIARY, this::rewardUnused) > 0)
		{
			saveProgress();
			selectCurrentStep();
		}
	}

	private Quest questFor(String constant)
	{
		try
		{
			return Quest.valueOf(constant);
		}
		catch (IllegalArgumentException e)
		{
			// The data was generated against a newer RuneLite than this build.
			log.debug("unknown quest constant {}", constant);
			return null;
		}
	}

	// --- events ------------------------------------------------------------

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		progressReady = false;
		clientThread.invokeLater(() ->
		{
			if (guide == null) { return; }
			loadProgress();
			questProgress.clear();
			actionProgress.clear();
			itemGoalProgress.clear();
			withdrawTracker.clear();
			lastInstruction = null;
			final Progress loaded = progress;
			final GuidePanel shown = panel;
			SwingUtilities.invokeLater(() ->
			{
				if (shown != null && shown == panel && progress == loaded)
				{
					shown.setProgress(loaded);
				}
			});
			selectCurrentStep();
			questCheckPending = true;
		});
	}

	@Subscribe
	public void onRuneScapeProfileChanged(net.runelite.client.events.RuneScapeProfileChanged event)
	{
		onProfileChanged(null);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		sceneTracker.onGameStateChanged(event);
		if (event.getGameState() == GameState.LOGIN_SCREEN
			|| event.getGameState() == GameState.HOPPING)
		{
			automaticRoutes.reset();
			routeWatch.reset();
			quickRoute.reset();
			buyProgress.pause();
			planner.save();
			if (event.getGameState() == GameState.HOPPING) { doneProgress.hopped(); }
			else { doneProgress.clear(); }
			rewardWatch.clear();
			progressReady = false;
			currentStep = null;
			sceneTracker.clear();
			questProgress.clear();
			actionProgress.clear();
			itemGoalProgress.clear();
			questStatusFor = null;
			playerAt = null;
			lastInstruction = null;
			worldMapMarker.clear();
			groundItems.clear();
			withdrawTracker.clear();
			bankHelper.clear();
			withdrawOverlay.clear();
			searchedObjects.clear();
			pathTracker.clear();
			bankTracker.clear();
			approachTracker.clear();
		}
		if (event.getGameState() == GameState.LOADING
			|| event.getGameState() == GameState.HOPPING)
		{
			// The scene is rebuilt, so every cached scan is stale.
			inHouse = false;
			hit.clear();
			approachTracker.onSceneChanged();
			groundItems.onSceneChanged();
			bankTracker.onSceneChanged();
			pathTracker.onSceneChanged();
			pathTracker.clear();
		}
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			onProfileChanged(null);
			clientThread.invokeLater(() ->
			{
				syncQuestCompletion();
				syncDiaryCompletion();
				syncSkillCompletion();
				syncQuestProgress();
			});
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (!progressReady || guide == null || client.getGameState() != GameState.LOGGED_IN) { return; }
		// First of all: everything below decides using where the player is, and the panel's thread reads this same
		// snapshot rather than the client.
		playerAt = RealPoint.of(client, client.getLocalPlayer());
		if (config.autoTickTips() && Tips.tick(progress, guide))
		{
			saveProgress();
			selectCurrentStep();
		}

		// Order matters.
		dialogueHighlighter.onTick();
		refreshQuestInstruction();
		sceneTracker.update();
		sceneTracker.updateTravel(playerAt);
		refreshQuestSideTasks();
		// What the quest needs is worth taking out even when its steps are not shown.
		bankHelper.update(currentStep, currentStep != null && currentStep.isQuestStep()
			? resolveInstruction(currentStep) : null);
		syncSetup();
		syncArrived();
		syncBuying();
		syncAcquired();
		syncItemGoal();
		syncDone();
		syncBankTrip();
		syncInventoryAction();
		findPlace();
		refreshPlan();
		// Acquiring an explicit quest item need not move a varbit (Waterfall's book is received before it is
		// read).
		syncQuestProgress();
		groundItems.onTick(withdrawTracker.carried());
		approachTracker.update();
		bankTracker.update(sceneTracker.getStep());
		countStops(sceneTracker.getStep());
		pathTracker.update();
		if (pathTracker.takeRouteTurned()) { worldMapMarker.setStep(currentStep, lastInstruction); }
		// Deferred out of onVarbitChanged, which runs inside a client script where Quest.getState is not allowed.
		if (rewardWatch.isWaiting() && rewardWatch.isOver(carriedNow(), client.getTickCount())) { questCheckPending = true; }
		if (questCheckPending)
		{
			questCheckPending = false;
			syncDiaryCompletion();
			syncSkillCompletion();
			syncQuestCompletion();
			questStatusFor = null;
		}
		refreshQuestStatus();
		updateAutomaticRoute();
		watchRoutes();
		askQuickestRoute();
		colourRoutes();
	}

	private void refreshQuestStatus()
	{
		final Step current = currentStep;
		if (current == null || current.getId().equals(questStatusFor))
		{
			return;
		}
		questStatusFor = current.getId();
		current.followQuest(constant ->
		{
			final Quest quest = questFor(constant);
			return quest != null && quest.getState(client) == QuestState.FINISHED;
		});
		final List<String> unfinished = new ArrayList<>();
		for (String constant : current.getQuestFinish())
		{
			final Quest quest = questFor(constant);
			if (quest != null && quest.getState(client) != QuestState.FINISHED)
			{
				unfinished.add(quest.getName());
			}
		}
		final Quest part = current.getQuestPart() == null ? null : questFor(current.getQuestPart());
		currentStepOverlay.setQuestStatus(current, unfinished, part == null ? null : part.getName());
	}

	private boolean rewardUnused(Step step)
	{
		return rewardWatch.holdsBack(step, progress.firstIncompleteStep(guide), carriedNow(), client.getTickCount());
	}

	private Map<Integer, Integer> carriedNow()
	{
		final Map<Integer, Integer> carried = new HashMap<>();
		tally(carried, client.getItemContainer(InventoryID.INV));
		return carried;
	}

	private boolean questsFinished(Step step)
	{
		for (String constant : step.getQuestFinish())
		{
			final Quest quest = questFor(constant);
			if (quest == null || quest.getState(client) != QuestState.FINISHED) { return false; }
		}
		return true;
	}

	private void refreshQuestSideTasks()
	{
		Step current = currentStep;
		QuestHelperSteps helper = current == null || guide == null ? null
			: guide.getQuestHelpers().get(current.getQuestHelper());
		QuestHelperSteps.Var var = helper == null ? null : helper.getVar();
		if (!progressReady || var == null)
		{
			currentStepOverlay.setSideTasks(current, Collections.emptyList());
			groundItems.setAlongside(Collections.emptySet());
			return;
		}
		int value = var.isVarbit() ? client.getVarbitValue(var.getId()) : client.getVarpValue(var.getId());
		final List<Step> tasks = QuestSideTasks.visible(current, guide.errandsDuring(current), value, progress::isComplete);
		currentStepOverlay.setSideTasks(current, tasks);
		followSideTasks(current, tasks, value);
	}

	private void followSideTasks(Step current, List<Step> tasks, int questValue)
	{
		final Set<Integer> wanted = new HashSet<>();
		boolean ticked = false;
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory != null && tasks.stream().anyMatch(QuestSideTasks::isWatched))
		{
			final Map<Integer, Integer> held = new HashMap<>();
			tally(held, inventory);
			final Map<Integer, Integer> carried = unnoted(held);
			for (Step task : tasks)
			{
				if (!QuestSideTasks.isWatched(task)) { continue; }
				if (!QuestSideTasks.isDone(task, questValue, carried))
				{
					for (ItemRef item : task.getPickUps()) { wanted.addAll(item.getIds()); }
				}
				else if (config.autoTickAcquired() && current == progress.firstIncompleteStep(guide))
				{
					progress.setComplete(task.getId(), true);
					ticked = true;
				}
			}
		}
		groundItems.setAlongside(wanted);
		if (ticked)
		{
			saveProgress();
			selectCurrentStep();
		}
	}

	/** A wanted item hit the floor -- the chicken's bones and feather. */
	@Subscribe
	public void onItemSpawned(ItemSpawned event)
	{
		groundItems.onItemSpawned(event);
	}

	/** Someone picked it up, which may or may not have been this player. */
	@Subscribe
	public void onItemDespawned(ItemDespawned event)
	{
		groundItems.onItemDespawned(event);
	}

	/** What the player is carrying changed, so the missing list has too. */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.BANK) { planner.bankChanged(event.getItemContainer()); }
		if (progressReady && guide != null
			&& (event.getContainerId() == InventoryID.INV || event.getContainerId() == InventoryID.WORN))
		{
			withdrawTracker.update(guide, currentStep);
		}
	}

	private void syncArrived()
	{
		if (!progressReady || !config.autoTickArrival() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}

		final Step current = progress.firstIncompleteStep(guide);
		final WorldPoint where = current == null ? null : current.getArrivesAt();
		final WorldPoint at = playerAt;
		if (where == null || at == null)
		{
			return;
		}

		if (AutoTick.arrived(current, at, ARRIVAL_TILES))
		{
			progress.setComplete(current.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	private void syncAcquired()
	{
		if (!progressReady || !config.autoTickAcquired() || guide == null
			|| client.getGameState() != GameState.LOGGED_IN) { return; }
		final Step current = progress.firstIncompleteStep(guide);
		// With a rule of its own, that decides: 190 items never are in one bag.
		if (current == null || !current.isAcquires() || current.getDoneWhen() != null) { return; }
		final Completion extra = current.getCompletion();
		if (extra != null && (!extra.isSatisfiedBy(client::getVarpValue, this::realLevel)
			|| (extra.hasDiaryCondition() && !config.autoTickDiaries())
			|| (extra.hasSkillCondition() && !config.autoTickSkills()))) { return; }
		final Map<Integer, Integer> held = new HashMap<>();
		tally(held, client.getItemContainer(InventoryID.INV));
		tally(held, client.getItemContainer(InventoryID.WORN));
		if (HeldItems.satisfied(current, current.isBuying() ? buyProgress.counted(current, unnoted(held), false) : held))
		{
			progress.setComplete(current.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	/** Only words are added: no option is moved, taken away or stopped. */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (progressReady) { planner.markMenu(event.getMenuEntry()); }
	}

	@Subscribe
	public void onVarClientIntChanged(VarClientIntChanged event)
	{
		// Later, as the box writes its question only after saying it is open.
		if (event.getIndex() == VarClientID.MESLAYERMODE) { clientThread.invokeLater(amountBox::changed); }
	}

	private void syncBuying()
	{
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null)
		{
			buyProgress.pause();
			return;
		}
		final Step current = progress.firstIncompleteStep(guide);
		final Map<Integer, Integer> held = new HashMap<>();
		tally(held, inventory);
		tally(held, client.getItemContainer(InventoryID.WORN));
		buyProgress.observe(current == null ? null : progress.sectionOf(guide, current), current, unnoted(held),
			shopOverlay.isOpen(), atBank());
		if (buyProgress.isDirty() && progressProfile != null && progressProfile.equals(configManager.getRSProfileKey()))
		{
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, progressProfile, BUYING_KEY, buyProgress.save());
		}
	}

	private void countStops(Step step)
	{
		if (step == null || step.getStops().size() < 2 || step.getDoneWhen() == null) { return; }
		final List<DoneWhen.Var> kept = step.getDoneWhen().getVars();
		int done = 0;
		while (done < kept.size() && reached(kept.get(done))) { done++; }
		step.setStopsDone(kept.isEmpty() ? doneProgress.getDone() : done);
	}

	private void syncDone()
	{
		if (!progressReady || guide == null || client.getGameState() != GameState.LOGGED_IN) { return; }
		final Step current = progress.firstIncompleteStep(guide);
		// Watched without the ticking as well: it knows which of a step's places have been used.
		doneProgress.watch(current);
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (current == null || current.getDoneWhen() == null || inventory == null) { return; }
		final Map<Integer, Integer> worn = new HashMap<>();
		tally(worn, client.getItemContainer(InventoryID.WORN));
		final Map<Integer, Integer> held = new HashMap<>(worn);
		tally(held, inventory);
		if (doneProgress.observe(playerAt, dialogueHighlighter.talking(), inHouse, unnoted(held), worn,
			this::experience, this::reached, around)
			&& config.autoTickDone() && questsFinished(current))
		{
			progress.setComplete(current.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	private final DoneProgress.Around around = new DoneProgress.Around()
	{
		@Override
		public Map<Integer, Integer> banked()
		{
			final ItemContainer bank = client.getItemContainer(InventoryID.BANK);
			if (bank == null) { return null; }
			final Map<Integer, Integer> held = new HashMap<>();
			tally(held, bank);
			return held;
		}

		@Override
		public Map<Integer, Integer> bag()
		{
			final Map<Integer, Integer> held = new HashMap<>();
			tally(held, client.getItemContainer(InventoryID.INV));
			return unnoted(held);
		}

		@Override
		public int freeSlots()
		{
			final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
			return inventory == null ? 28 : 28 - inventory.count();
		}

		@Override
		public Map<Integer, Integer> bought(Step step, Map<Integer, Integer> held, boolean inBank)
		{
			return buyProgress.counted(step, held, inBank);
		}

		@Override
		public boolean shopping()
		{
			final Widget shop = client.getWidget(InterfaceID.Shopmain.ITEMS);
			return shop != null && !shop.isHidden();
		}

		@Override
		public boolean banking() { return isOpen(net.runelite.api.gameval.InterfaceID.Bankmain.ITEMS); }

		@Override
		public boolean sees(DoneWhen.Room room)
		{
			// Walks the whole scene, so not every tick.
			return inHouse && client.getTickCount() % 3 == 0 && houseRooms.has(room);
		}

		@Override
		public int boosted(String skill)
		{
			final Skill which = Skill.valueOf(skill);
			return client.getBoostedSkillLevel(which) - client.getRealSkillLevel(which);
		}
	};

	private WorldPoint clickedWhere(MenuOptionClicked event)
	{
		final NPC npc = event.getMenuEntry().getNpc();
		if (npc != null) { return RealPoint.of(client, npc); }
		final String action = event.getMenuAction().name();
		if (!action.startsWith("GAME_OBJECT_") && !action.equals("WIDGET_TARGET_ON_GAME_OBJECT")
			&& !action.startsWith("GROUND_ITEM_")) { return null; }
		final WorldView view = client.getTopLevelWorldView();
		return view == null ? null : RealPoint.of(client,
			WorldPoint.fromScene(view, event.getParam0(), event.getParam1(), view.getPlane()));
	}

	private int experience(String skill)
	{
		return client.getSkillExperience(Skill.valueOf(skill.toUpperCase(java.util.Locale.ROOT)));
	}

	private boolean reached(DoneWhen.Var var)
	{
		return var.reached(var.isVarbit() ? client.getVarbitValue(var.getId()) : client.getVarpValue(var.getId()));
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (event.getHitsplat().isMine() && event.getActor() instanceof NPC)
		{
			hit.add(((NPC) event.getActor()).getIndex());
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath event)
	{
		if (event.getActor() instanceof NPC && hit.remove(((NPC) event.getActor()).getIndex()))
		{
			doneProgress.killed(event.getActor().getName());
		}
	}

	private void syncItemGoal()
	{
		if (!progressReady || guide == null || client.getGameState() != GameState.LOGGED_IN) { return; }
		final Step current = progress.firstIncompleteStep(guide);
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (current == null || current.getItemGoal() == null || inventory == null)
		{
			itemGoalProgress.clear();
			return;
		}
		final Map<Integer, Integer> held = new HashMap<>();
		tally(held, inventory);
		final boolean nothingCarried = held.isEmpty();
		tally(held, client.getItemContainer(InventoryID.WORN));
		if (itemGoalProgress.observe(current, unnoted(held),
			buyProgress.counted(current, unnoted(held), false), nothingCarried, atBank())
			&& config.autoTickAcquired() && questsFinished(current) && isDressed(current))
		{
			progress.setComplete(current.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	private boolean isDressed(Step step)
	{
		return step.getPutOn().isEmpty() || bankHelper.getStep() == step && bankHelper.getPutOn() == null;
	}

	private void syncBankTrip()
	{
		final Step step = bankHelper.getStep();
		if (step == null || !config.autoTickAcquired() || !bankHelper.isTripDone() || !isDressed(step)
			|| !(step.isWithdraw() || step.isBanking())
			|| step.getItemGoal() != null || step.getCompletion() != null || step.isQuestStep()
			|| step != progress.firstIncompleteStep(guide))
		{
			return;
		}
		progress.setComplete(step.getId(), true);
		saveProgress();
		selectCurrentStep();
	}

	private void syncSetup()
	{
		// The step the helper read, not the current one: the panel can select another between the two, and it
		// would be ticked on the wrong answer.
		final Step step = bankHelper.getStep();
		if (step == null || step != currentStep || step.getSetup().isEmpty())
		{
			return;
		}
		final SetupPart part = bankHelper.getPart();
		if (part != step.getSetupNow())
		{
			step.setSetupNow(part);
			// The next part can be about somebody else, somewhere else.
			groundItems.setStep(step, lastInstruction);
			worldMapMarker.setStep(step, lastInstruction);
			sceneTracker.setStep(step, labelFor(step), lastInstruction);
			pathTracker.clear();
			approachTracker.clear();
			bankTracker.clear();
		}
		final List<String> remembered = setupProgress.takeChanges();
		final String account = progressProfile;
		if (remembered != null && account != null && account.equals(configManager.getRSProfileKey()))
		{
			configManager.setConfiguration(PingusHcimGuideConfig.GROUP, account, SETUP_KEY,
				String.join(",", remembered));
		}
		if (part == null && config.autoTickSetup() && step == progress.firstIncompleteStep(guide))
		{
			progress.setComplete(step.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	private Map<Integer, Integer> unnoted(Map<Integer, Integer> held)
	{
		final Map<Integer, Integer> items = new HashMap<>();
		for (Map.Entry<Integer, Integer> entry : held.entrySet())
		{
			final ItemComposition item = client.getItemDefinition(entry.getKey());
			final int id = item.getNote() == -1 ? entry.getKey() : item.getLinkedNoteId();
			items.merge(id, entry.getValue(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
		}
		return items;
	}

	private boolean atBank()
	{
		return isOpen(net.runelite.api.gameval.InterfaceID.Bankmain.ITEMS)
			|| isOpen(net.runelite.api.gameval.InterfaceID.BankDepositbox.INVENTORY);
	}

	private boolean isOpen(int component)
	{
		final Widget widget = client.getWidget(component);
		return widget != null && !widget.isHidden();
	}

	private void syncInventoryAction()
	{
		if (!progressReady || guide == null || client.getGameState() != GameState.LOGGED_IN) { return; }
		final Step current = currentStep;
		if (current == null || current.getInventoryAction() == null
			|| !current.getInventoryAction().isRecipe()) { actionProgress.clear(); return; }
		final ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null) { actionProgress.clear(); return; }
		final Map<Integer, Integer> held = new HashMap<>();
		tally(held, inventory);
		final Widget bank = client.getWidget(net.runelite.api.gameval.InterfaceID.Bankmain.ITEMS);
		final boolean completed = actionProgress.observe(current, held, bank != null && !bank.isHidden());
		if (completed && config.autoTickInventoryActions()
			&& current == progress.firstIncompleteStep(guide))
		{
			progress.setComplete(current.getId(), true);
			saveProgress();
			selectCurrentStep();
		}
	}

	private static void tally(Map<Integer, Integer> into, ItemContainer container)
	{
		if (container == null)
		{
			return;
		}
		for (Item item : container.getItems())
		{
			if (item != null && item.getId() >= 0)
			{
				// Not "> 0".
				into.merge(item.getId(), Math.max(1, item.getQuantity()),
					(a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
			}
		}
	}

	/** A line of NPC dialogue, for Quest Helper's DialogRequirement. */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM
			|| event.getType() == ChatMessageType.ENGINE || event.getType() == ChatMessageType.MESBOX)
		{
			observations.message(Text.sanitize(event.getMessage()), playerAt);
		}
		if (event.getType() != ChatMessageType.DIALOG)
		{
			return;
		}
		final String name = client.getLocalPlayer() == null ? null : client.getLocalPlayer().getName();
		observations.dialog(Text.sanitize(event.getMessage()), name);
		doneProgress.heard(Text.sanitize(event.getMessage()));
		if (currentStep != null)
		{
			setupProgress.heard(currentStep, Text.sanitize(event.getMessage()));
		}
	}

	/** A dialogue that must still be on screen stops counting once it is not. */
	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		final int group = event.getGroupId();
		if (group != InterfaceID.CHAT_LEFT && group != InterfaceID.CHAT_RIGHT
			&& group != InterfaceID.OBJECTBOX)
		{
			return;
		}
		clientThread.invokeAtTickEnd(() ->
		{
			final Widget modal = client.getWidget(InterfaceID.Chatbox.CHATMODAL);
			if (modal == null || modal.isHidden())
			{
				observations.dialogueClosed();
			}
		});
	}

	/** A level went up, which is the only thing that can finish a skill step. */
	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		levelsChanged = true;
		questCheckPending = true;
	}

	/**
	 * Diary bits, skill targets and quest vars all flip the moment the work is done, so waiting for the next
	 * login would leave a finished step un-ticked.
	 */
	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		// Batch the guide-wide completion sweeps on GameTick.
		pathTracker.onVariablesChanged();
		sceneTracker.onVariablesChanged();
		questCheckPending = true;
	}

	/** Resolve explicit guide-bank searches after Bank Tags' default-priority filter. */
	@Subscribe(priority = -1)
	public void onScriptCallbackEvent(net.runelite.api.events.ScriptCallbackEvent event)
	{
		if (!"bankSearchFilter".equals(event.getEventName()) || !config.registerBankTags())
		{
			return;
		}
		bankTags.filterSearch(client.getIntStack(), client.getIntStackSize(),
			client.getObjectStack(), client.getObjectStackSize());
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		sceneTracker.onNpcSpawned(event);
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		sceneTracker.onNpcDespawned(event);
		hit.remove(event.getNpc().getIndex());
	}

	private void onSceneObject(TileObject object, boolean spawned)
	{
		pathTracker.onSceneObjectChanged(object);
		sceneTracker.onSceneObjectChanged(object, spawned);
		approachTracker.onSceneObjectChanged(object);
		bankTracker.onSceneObjectChanged(object);
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		inHouse |= event.getGameObject().getId() == ObjectID.POH_EXIT_PORTAL;
		onSceneObject(event.getGameObject(), true);
	}

	/** Remember which of several identical objects the player has already tried. */
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		final Widget clicked = event.getWidget();
		if (clicked != null && clicked.getId() == InterfaceID.Bankmain.ITEMS
			&& bankHelper.isTooMany(event.getMenuOption(), clicked.getItemId(), clicked.getItemQuantity()))
		{
			event.consume();
			return;
		}
		if (clicked != null && clicked.getId() == InterfaceID.Bankmain.ITEMS)
		{
			amountBox.clicked(event.getMenuOption(), clicked.getItemId(), clicked.getItemQuantity());
		}
		else if (clicked != null && clicked.getId() == InterfaceID.Shopmain.ITEMS)
		{
			shopOverlay.buying(Text.removeTags(event.getMenuOption()), clicked.getItemId());
		}
		if (event.getMenuAction() != null)
		{
			doneProgress.clicked(event.getMenuOption(), Planner.withoutNote(Text.removeTags(event.getMenuTarget())), clickedWhere(event));
		}
		if (event.getMenuAction() == null
			|| !event.getMenuAction().name().startsWith("GAME_OBJECT_"))
		{
			return;
		}

		final List<TileObject> outlined = sceneTracker.getObjects();
		if (outlined.size() < 2)
		{
			return;
		}

		for (TileObject object : outlined)
		{
			final LocalPoint at = object.getLocalLocation();
			if (at != null && at.getSceneX() == event.getParam0()
				&& at.getSceneY() == event.getParam1())
			{
				searchedObjects.searched(object.getWorldLocation());
				return;
			}
		}
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		onSceneObject(event.getGameObject(), false);
	}

	@Subscribe
	public void onWallObjectSpawned(WallObjectSpawned event)
	{
		onSceneObject(event.getWallObject(), true);
	}

	@Subscribe
	public void onWallObjectDespawned(WallObjectDespawned event)
	{
		onSceneObject(event.getWallObject(), false);
	}

	@Subscribe
	public void onGroundObjectSpawned(GroundObjectSpawned event)
	{
		onSceneObject(event.getGroundObject(), true);
	}

	@Subscribe
	public void onGroundObjectDespawned(GroundObjectDespawned event)
	{
		onSceneObject(event.getGroundObject(), false);
	}

	@Subscribe
	public void onDecorativeObjectSpawned(DecorativeObjectSpawned event)
	{
		onSceneObject(event.getDecorativeObject(), true);
	}

	@Subscribe
	public void onDecorativeObjectDespawned(DecorativeObjectDespawned event)
	{
		onSceneObject(event.getDecorativeObject(), false);
	}

	private void releaseTrackers()
	{
		automaticRoutes.reset();
		final PluginMessage ownColours = routeColour.restore(ownRouteColours());
		if (ownColours != null) { eventBus.post(ownColours); }
		doneProgress.clear();
		rewardWatch.clear();
		bankTags.clear();
		// It may have to give the open bank its own view back.
		clientThread.invokeLater(bankHelper::shutDown);
		clientThread.invokeLater(amountBox::clear);
		withdrawTracker.clear();
		withdrawOverlay.clear();
		pathTracker.clear();
		approachTracker.clear();
		bankTracker.clear();
		questProgress.clear();
		actionProgress.clear();
		itemGoalProgress.clear();
		sectionImages.clear();
		worldMapMarker.clear();
		sceneTracker.clear();
		groundItems.clear();
		setupReminder.clear();
		dialogueHighlighter.clear();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!PingusHcimGuideConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}
		// Saving ticks emits ConfigChanged twice.
		if (PROGRESS_KEY.equals(event.getKey()) || MANUAL_KEY.equals(event.getKey())
			|| "legacyProgressAccount".equals(event.getKey())
			|| CurrentStepOverlay.PUT_KEY.equals(event.getKey())
			|| Planner.BANK_KEY.equals(event.getKey()) || Planner.TIME_KEY.equals(event.getKey()))
		{
			return;
		}
		if ("highlightColor".equals(event.getKey()))
		{
			clientThread.invokeLater(routeColour::changed);
		}
		if ("alwaysUseShortestPath".equals(event.getKey()))
		{
			clientThread.invokeLater(automaticRoutes::reset);
		}
		if ("registerBankTags".equals(event.getKey()))
		{
			if (config.registerBankTags())
			{
				bankTags.register(guide);
			}
			else
			{
				bankTags.clear();
			}
		}
		questCheckPending = true;
		levelsChanged = true;
		if ("showWorldMapPoint".equals(event.getKey()) || "highlightColor".equals(event.getKey()))
		{
			final Guide selectedGuide = guide;
			clientThread.invokeLater(() ->
			{
				if (guide != null && guide == selectedGuide && progressReady)
				{
					worldMapMarker.setStep(currentStep, lastInstruction);
				}
			});
		}
		if (panel != null)
		{
			if ("loadSetupImages".equals(event.getKey()))
			{
				panel.refreshImages();
			}
			panel.refresh(currentStep);
		}
	}
}
