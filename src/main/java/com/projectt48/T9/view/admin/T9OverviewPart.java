package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.BootReport;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.functions.T9Version;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DnsSummary;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.AlertService;
import com.projectt48.T9.service.BackupScheduler;
import com.projectt48.T9.service.DnsConfigurationService;
import com.projectt48.T9.service.HistoryService;
import com.projectt48.T9.service.InternalSettingService;
import com.projectt48.T9.service.NetworkChangeDetector;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.vaadinUi.components.adminpanel.AdminPanel;
import com.projectt48.vaadinUi.components.adminpanel.AdminPanelItem;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.Skeleton;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * La première page de la console, qui répond à trois questions : est-ce que ça marche, quelle est mon
 * adresse, qu'est-ce qui m'attend. Le moteur et les entrées DNS s'y suivent en direct.
 */
public final class T9OverviewPart extends Composite<Div> implements UpdateServiceListener {

    private static final Duration EXPIRES_SOON = Duration.ofDays(30);
    private static final int SHOWN_FAILURES = 5;

    private final PanelContext context;

    private final AdminPanel engine;
    private final Span lastSuccess = new Span();
    private final Span nextUpdate = new Span("—");

    private final AdminPanel entries;
    private final Span followed = new Span();
    private final Span ignored = new Span();

    private final AdminPanel address;
    private final Span ipV4 = new Span();
    private final Span ipV6 = new Span();
    private final Span checkedAt = new Span();
    private int awaitedAnswers;
    private boolean addressFound;

    public T9OverviewPart(PanelContext context) {
        this.context = context;
        getContent().getStyle()
                .set("display", "grid")
                .set("grid-template-columns", "repeat(auto-fit, minmax(min(100%, 21rem), 1fr))")
                .set("gap", "var(--space-4)");

        engine = panel("T9PanelOverviewUpdates", "gears")
                .addContent(new SpecSheet()
                        .add(context.translate("T9PanelOverviewLastSuccess"), () -> List.of(lastSuccess))
                        .add(context.translate("T9PanelColRemaining"), () -> List.of(nextUpdate)))
                .add(link("T9PanelEngineTitle", "T9PanelOverviewEngineHelp", T9Page.engine));
        entries = panel("T9PanelDns", "sitemap")
                .addContent(new SpecSheet()
                        .add(context.translate("T9PanelOverviewFollowed"), () -> List.of(followed))
                        .add(context.translate("T9PanelOverviewIgnored"), () -> List.of(ignored)));
        address = panel("T9PanelOverviewAddress", "globe")
                .addContent(new SpecSheet()
                        .add("IPv4", () -> List.of(ipV4))
                        .add("IPv6", () -> List.of(ipV6))
                        .add(context.translate("T9PanelOverviewCheckedAt"), () -> List.of(checkedAt)))
                .add(AdminPanelItem.of(context.translate("T9PanelOverviewCheckAgain"),
                        context.translate("T9PanelOverviewCheckAgainHelp"), this::lookUpAddress))
                .add(link("T9PanelHistoryAddresses", "T9PanelHistoryAddressesHelp", T9Page.dnsHistory));
        getContent().add(engine, entries, address, waiting(), server());

        show(DnsConfigurationService.summary());
        lookUpAddress();
    }

    private AdminPanel panel(String titleKey, String icon) {
        final AdminPanel panel = new AdminPanel(context.translate(titleKey))
                .setIcon(FontAwesomeIcon.of(FontAwesomeStyle.SOLID, icon))
                // la réponse d'abord, les liens ensuite
                .setContentFirst(true);
        // la page défile déjà : pas de liste qui défile dans chaque panneau
        panel.getStyle().set("--admin-panel-items-height", "none").set("--admin-panel-description-height", "none");
        return panel;
    }

    private AdminPanelItem link(String labelKey, String descriptionKey, T9Page page) {
        return AdminPanelItem.link(context.translate(labelKey), context.translate(descriptionKey), page.address());
    }

    // ---------------------------------------------------------------- est-ce que ça marche ?

    private void show(DnsSummary summary) {
        lastSuccess.setText(summary.lastSuccess() == 0 ? context.translate("T9PanelOverviewNever")
                : PanelContext.formatTime(summary.lastSuccess()));
        followed.setText(String.valueOf(summary.followed()));
        ignored.setText(String.valueOf(summary.ignored()));

        final List<DnsSummary.Failing> failing = summary.failing();
        if (!failing.isEmpty()) {
            entries.setStatus(context.line("T9PanelOverviewFailing", failing.size()), Tone.ERROR);
        } else if (summary.followed() == 0) {
            entries.setStatus(context.translate("T9PanelOverviewNoneFollowed"), Tone.NEUTRAL);
        } else {
            entries.setStatus(context.translate("T9PanelOverviewNoFailure"), Tone.SUCCESS);
        }

        entries.removeAll();
        failing.stream().limit(SHOWN_FAILURES).forEach(entry -> entries.add(AdminPanelItem.builder(entry.name())
                .description(T9Names.user(entry.idUser()) + (entry.error() == null ? "" : " — " + entry.error()))
                .badge(context.label(entry.state()), Tone.ERROR)
                .href(T9Page.dnsEntries.address())
                .build()));
        entries.add(link("T9PanelOverviewAllEntries", "T9PanelOverviewAllEntriesHelp", T9Page.dnsEntries));
    }

    private static Tone toneOf(SyncState status) {
        return switch (status) {
            case STOPPED -> Tone.WARNING;
            case IDLE -> Tone.SUCCESS;
            default -> Tone.INFO;
        };
    }

    @Override
    public void onStatusChanged(SyncState newStatus) {
        follow(() -> {
            engine.setStatus(context.label(newStatus), toneOf(newStatus));
            if (newStatus == SyncState.STOPPED) nextUpdate.setText("—");
        });
    }

    @Override
    public void onCountdownTick(Countdown snapshot) {
        if (!UpdateService.getInstanceUpdateService().isServiceRunning() || snapshot.remainingSeconds().isEmpty()) return;
        final long next = Collections.min(snapshot.remainingSeconds().values());
        follow(() -> nextUpdate.setText(PanelContext.formatDuration(next)));
    }

    @Override
    public void onItemProcessed(String idDomain, DnsEntry item) {
        if (item.getInternalData().getSyncState() == SyncState.PENDING) return;
        try {
            final DnsSummary summary = DnsConfigurationService.summary();
            follow(() -> show(summary));
        } catch (IllegalStateException unreadable) {
            // l'écran garde ses derniers chiffres, et reste abonné au moteur
            LogAPI.warn(LogChannel.globalLog.getValue(), "vue d'ensemble non actualisée : " + unreadable.getMessage());
        }
    }

    /** Le moteur appelle depuis son propre fil, sans session : traduire et toucher à l'écran se fait ici, sinon l'écran est désabonné. */
    private void follow(Runnable change) {
        getUI().ifPresent(ui -> ui.access(change::run));
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UpdateService.getInstanceUpdateService().addListener(this);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        UpdateService.getInstanceUpdateService().removeListener(this);
        super.onDetach(event);
    }

    // ---------------------------------------------------------------- quelle est mon adresse ?

    private void lookUpAddress() {
        if (awaitedAnswers > 0) return;
        awaitedAnswers = 2;
        addressFound = false;
        address.setStatus(null, Tone.NEUTRAL);
        checkedAt.setText("—");
        final UI ui = UI.getCurrent();
        lookUp(ui, true, ipV4, "settingNoIPv4");
        lookUp(ui, false, ipV6, "settingNoIPv6");
    }

    private void lookUp(UI ui, boolean ipv4, Span shown, String missingKey) {
        shown.removeAll();
        shown.add(Skeleton.rect("10rem", "1.2em").setLabel(Skeleton.LABEL_LOADING, context.translate("UiLoading")));
        PublicIpLookup.start(ui, context.currentActor(), ipv4, found -> {
            shown.setText(found == null ? context.translate(missingKey) : withDate(found, ipv4));
            addressFound |= found != null;
            if (--awaitedAnswers > 0) return;
            checkedAt.setText(PanelContext.formatTime(System.currentTimeMillis()));
            if (!addressFound) address.setStatus(context.translate("T9PanelOverviewNoAddress"), Tone.ERROR);
        });
    }

    /** L'adresse, et depuis quand les fournisseurs donnent la même. */
    private String withDate(String address, boolean ipv4) {
        return HistoryService.latestAddress(ipv4)
                .map(latest -> context.translate("T9PanelOverviewSince").formatted(address, PanelContext.formatTime(latest.since())))
                .orElse(address);
    }

    // ---------------------------------------------------------------- qu'est-ce qui m'attend ?

    private AdminPanel waiting() {
        final AdminPanel panel = panel("T9PanelOverviewWaiting", "bell");

        final long pending = context.store().sections().stream().filter(context.store()::hasPending).count();
        if (pending > 0) panel.add(waiting("CsPendingTitle", context.translate("T9PanelOverviewPendingHelp"), pending, T9Page.pendingChanges));

        final long soon = System.currentTimeMillis() + EXPIRES_SOON.toMillis();
        final List<ServiceUser> expiring = ServiceUserService.getAllUsers().stream()
                .filter(user -> user.status() == UserServiceStatus.userEnabled && user.expiresAt() < soon)
                .toList();
        if (!expiring.isEmpty()) {
            panel.add(waiting("T9PanelOverviewExpiring", expiring.stream().map(user -> T9Names.user(user.idUser()))
                    .collect(Collectors.joining(", ")), expiring.size(), T9Page.serviceUsers));
        }

        if (!NetworkChangeDetector.getInstance().isRunning()) {
            panel.add(link("T9PanelOverviewDetectorStopped", "T9PanelOverviewDetectorStoppedHelp", T9Page.network));
        }

        if (!BackupScheduler.setting().enabled()) {
            panel.add(link("T9PanelOverviewNoBackup", "T9PanelOverviewNoBackupHelp", T9Page.backups));
        } else {
            BackupScheduler.failure().ifPresent(reason -> panel.add(AdminPanelItem.link(
                    context.translate("T9PanelOverviewBackupFailed"), reason, T9Page.backups.address())));
        }

        // une alerte perdue laisserait croire que tout va bien
        AlertService.lastDelivery().filter(delivery -> !delivery.accepted()).ifPresent(delivery -> panel.add(AdminPanelItem.link(
                context.translate("T9PanelOverviewAlertLost"), PanelContext.formatTime(delivery.at()) + " — " + delivery.detail(),
                T9Page.alerts.address())));

        return panel.size() == 0
                ? panel.setStatus(context.translate("T9PanelOverviewNothing"), Tone.SUCCESS)
                        .setDescription(context.translate("T9PanelOverviewNothingHelp"))
                : panel.setStatus(context.line("T9PanelOverviewToSee", panel.size()), Tone.WARNING);
    }

    private AdminPanelItem waiting(String labelKey, String description, long count, T9Page page) {
        return AdminPanelItem.builder(context.translate(labelKey))
                .description(description)
                .badge(String.valueOf(count), Tone.WARNING)
                .href(page.address())
                .build();
    }

    // ----------------------------------------------------------------

    private AdminPanel server() {
        final BootReport report = context.store().lastBootReport();
        final SpecSheet facts = new SpecSheet()
                .add(context.translate("T9PanelActivePort"), InternalSettingService.listeningPortText())
                .add(context.translate("T9PanelRealm"), AccountBootstrap.realmId())
                .add(context.translate("T9PanelRunAtStartup"), yesNo(InternalSettingService.loadConfiguration().runServiceInStartupApp()))
                .add(context.translate("CsSystemSupervised"), yesNo(context.restart().isSupervised()))
                .add(context.translate("T9PanelLastBoot"), report == null ? "—" : PanelContext.formatTime(report.timestamp()));
        if (report != null) {
            facts.add(context.translate("T9PanelLastBootChanges"), context.translate("T9PanelLastBootCounts")
                    .formatted(report.promoted().size(), report.failed().size(), report.adopted().size()));
        }
        return panel("T9PanelServer", "server")
                .setStatus(T9Version.version(), Tone.NEUTRAL)
                .addContent(facts)
                .add(link("T9PanelServer", "T9PanelOverviewServerHelp", T9Page.server));
    }

    private String yesNo(boolean value) {
        return context.translate(value ? "CsYes" : "CsNo");
    }
}
