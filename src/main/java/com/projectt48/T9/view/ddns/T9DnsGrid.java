package com.projectt48.T9.view.ddns;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.records.ZoneChanges;
import com.projectt48.T9.service.CloudflareConfigService;
import com.projectt48.T9.service.CloudflareEntryService;
import com.projectt48.T9.service.DnsConfigurationService;
import com.projectt48.T9.service.SettingService;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.popup.Popup;
import com.projectt48.vaadinUi.components.tags.Tags;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.DnsConfigurationService.getConfigurationDNS;

/**
 * Les entrées DNS d'une configuration de domaine, modifiables : suivi de chaque sous-domaine, type
 * d'adresse mis à jour, et suivi en direct du moteur — progression du cycle, lignes rafraîchies à
 * mesure qu'elles sont traitées, grille figée pendant la préparation et la mise à jour. Le domaine se met
 * à jour et sa zone se recharge d'ici, sans toucher aux autres ; une entrée s'y crée et s'y règle.
 */
public final class T9DnsGrid extends Composite<VerticalLayout> implements UpdateServiceListener {

    private final PanelContext context;
    private final String idUser;
    private final String idConf;
    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private final GridTable<DnsEntry> grid;
    private final List<DnsEntry> entries = new ArrayList<>();
    private final Checkbox all = new Checkbox();
    private final Button update;
    /** Vrai entre le lancement d'une mise à jour depuis cet écran et sa fin : lui seul en annonce le résultat. */
    private boolean updating;
    /** Vrai quand le compte à rebours de ce compte est à zéro : le cycle qui commence est le sien. */
    private boolean due;
    private String zone = "";

    public T9DnsGrid(PanelContext context, String idUser, String idConf) {
        this.context = context;
        this.grid = context.table();
        this.idUser = idUser;
        this.idConf = idConf;
        getContent().setPadding(false);
        getContent().setSpacing(false);
        getContent().setWidthFull();

        all.setAriaLabel(context.translate("T9PanelDnsFollowAll"));
        all.addValueChangeListener(event -> {
            if (event.isFromClient() && event.getValue() != null) verifyAll(event.getValue());
        });
        grid.addComponentColumnWithCustomHeader(all, this::verifiedBox);
        grid.addDynamicColumn(context.translate("registerSubDomainName"), DnsEntry::getSubDomainName, "140px");
        // à côté du nom : la colonne des actions, figée, cache les dernières quand la place manque
        grid.addComponentColumn(context.translate("registerState"), entry -> syncBadge(entry.getInternalData().getSyncState()),
                entry -> context.label(entry.getInternalData().getSyncState()));
        grid.addComponentColumn(context.translate("registerTypeIp"), this::ipSupportSelect);
        grid.addComponentColumn(context.translate("registerType"), entry -> recordTags(entry.getRecordTypeList()),
                entry -> recordText(entry.getRecordTypeList()));
        // une adresse IPv6 entière éloignerait les actions du nom : elle passe à la ligne
        grid.getGrid().getColumns().getLast().setAutoWidth(false).setWidth("170px").setFlexGrow(1);
        grid.addDynamicColumn(context.translate("registerLastSuccess"), entry -> time(entry.getInternalData().getLastSyncAt()), "165px");
        grid.addComponentColumn(context.translate("CsColActions"), this::action);
        grid.getGrid().getColumns().getLast().setFrozenToEnd(true);
        grid.setSearchable(true);
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelDnsEmpty")).compact(true).build());
        grid.enableFullWidthRow(this::details);
        load();

        update = PanelDialogs.button(context.translate("T9PanelDnsUpdate"), this::updateNow);
        final HorizontalLayout gestures = new HorizontalLayout();
        gestures.setWidthFull();
        gestures.setWrap(true);
        gestures.setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);
        for (ButtonRow gesture : List.of(new ButtonRow(ButtonClass.buttonBlue, update),
                PanelDialogs.action(context.translate("T9PanelDnsCreate"), ButtonClass.buttonGreen, () -> context.attempt(this::openCreation)),
                PanelDialogs.action(context.translate("T9PanelDnsReload"), ButtonClass.buttonGrey,
                        this::confirmReload))) {
            // une ligne d'action prend toute la largeur : côte à côte, chacune se contente de la sienne
            gesture.getElement().getStyle().set("width", "auto");
            gestures.add(gesture);
        }
        getContent().add(gestures, grid);
    }

    private void load() {
        final DnsList list = getAllConfigurationDNS(idUser, idConf);
        entries.clear();
        if (list != null) {
            entries.addAll(list.getDnsList());
            zone = list.getNameDomain();
        }
        // ce qui demande un geste d'abord
        entries.sort(Comparator.comparing(entry -> !needsAttention(entry)));
        all.setValue(!entries.isEmpty() && entries.stream().allMatch(DnsEntry::isDomainVerified));
        grid.setItems(entries);
        fitColumns();
    }

    /** Les états et les boutons d'une ligne changent : une colonne garde sinon la largeur des premiers, et les coupe. */
    private void fitColumns() {
        grid.getGrid().recalculateColumnWidths();
    }

    // ---------------------------------------------------------------- mettre à jour, recharger

    private void updateNow() {
        if (entries.stream().noneMatch(DnsEntry::isDomainVerified)) {
            PanelDialogs.notify(context.translate("T9PanelOverviewNoneFollowed"), false);
            return;
        }
        context.attempt(() -> {
            switch (UpdateService.getInstanceUpdateService().updateDomainNow(idUser, idConf)) {
                case STARTED -> {
                    updating = true;
                    update.setEnabled(false);
                    context.audit("dns.update", idConf, idUser);
                }
                case ALREADY_RUNNING -> PanelDialogs.notify(context.translate("T9PanelDnsUpdateRunning"), false);
                case USER_INACTIVE -> PanelDialogs.notify(inactive(), false);
            }
        });
    }

    /** Un titulaire ne peut pas s'activer lui-même : le message lui dit à qui s'adresser. */
    private String inactive() {
        return context.translate(context.forOperators() ? "T9PanelDnsUpdateInactive" : "T9PanelDnsUpdateSuspended");
    }

    private void confirmReload() {
        PanelDialogs.confirm(context, context.translate("T9PanelDnsReload"), context.translate("T9PanelDnsReloadConfirm"), () -> {
            final CloudflareConfigService.Result result = cloudflare.reload(idUser, idConf);
            switch (result.outcome()) {
                case UPDATED -> {
                    context.audit("dns.reload", idConf, idUser);
                    load();
                    showChanges(context, result.changes());
                }
                case INVALID_CREDENTIALS -> PanelDialogs.notify(context.translate("otherSnackbarErrorIdentifier"), false);
                default -> PanelDialogs.notify(context.translate("otherSnackbarConfNoExist"), false);
            }
        });
    }

    /** Ce qu'un rechargement a changé, entrée par entrée ; une simple notification s'il n'a rien changé. */
    static void showChanges(PanelContext context, ZoneChanges changes) {
        if (changes.isEmpty()) {
            PanelDialogs.notify(context.translate("T9PanelDnsReloadedSame"), true);
            return;
        }
        final SpecSheet names = new SpecSheet();
        if (!changes.added().isEmpty()) names.add(context.translate("T9PanelDnsReloadAdded"), String.join(", ", changes.added()));
        if (!changes.removed().isEmpty()) names.add(context.translate("T9PanelDnsReloadRemoved"), String.join(", ", changes.removed()));
        if (!changes.narrowed().isEmpty()) names.add(context.translate("T9PanelDnsReloadNarrowed"), String.join(", ", changes.narrowed()));
        if (!changes.unfollowed().isEmpty()) names.add(context.translate("T9PanelDnsReloadUnfollowed"), String.join(", ", changes.unfollowed()));
        PanelDialogs.open(context, context.translate("T9PanelDnsReloaded"), names);
    }

    // ---------------------------------------------------------------- créer, recréer, régler

    private void openCreation() {
        final AtomicReference<Popup> popup = new AtomicReference<>();
        popup.set(PanelDialogs.open(context, context.translate("T9PanelDnsCreate"), T9EntryForm.toCreate(context, zone,
                SettingService.getConfigurationSetting(idUser).getIpTypeVerify(), (name, families, ttl, proxied) -> context.attempt(() -> {
                    final CloudflareEntryService.Result result = CloudflareEntryService.create(idUser, idConf, name, families, ttl, proxied);
                    if (!accepted(result, "dns.create", "T9PanelDnsCreated")) return;
                    popup.get().close();
                    load();
                }))));
    }

    private void openSettings(DnsEntry entry) {
        final AtomicReference<Popup> popup = new AtomicReference<>();
        popup.set(PanelDialogs.open(context, context.translate("T9PanelDnsSettings") + " — " + entry.getSubDomainName(),
                T9EntryForm.toChange(context, entry, (ttl, proxied) -> context.attempt(() -> {
                    final CloudflareEntryService.Result result = CloudflareEntryService.change(idUser, idConf, entry, ttl, proxied);
                    if (!accepted(result, "dns.settings", "T9PanelDnsSettingsSaved")) return;
                    popup.get().close();
                    load();
                }))));
    }

    /** L'entrée revient dans la zone, puis une mise à jour du domaine constate qu'elle y est. */
    private void confirmRecreate(DnsEntry entry) {
        PanelDialogs.confirm(context, context.translate("T9PanelDnsRecreate"),
                context.translate("T9PanelDnsRecreateConfirm").formatted(entry.getSubDomainName()), () -> {
                    if (accepted(CloudflareEntryService.recreate(idUser, idConf, entry), "dns.recreate", "T9PanelDnsRecreated")) updateNow();
                });
    }

    /**
     * Inscrit et annonce le résultat d'une écriture.
     *
     * @return vrai si quelque chose a changé chez le registrar
     */
    private boolean accepted(CloudflareEntryService.Result result, String action, String doneKey) {
        final String refusal = switch (result.outcome()) {
            case DONE -> null;
            case PARTIAL -> context.line("T9PanelDnsPartial", result.detail());
            case INVALID_NAME -> context.translate("T9PanelDnsNameInvalid");
            case NAME_TAKEN -> context.translate("T9PanelDnsNameTaken").formatted(result.name());
            case NOT_IN_ZONE -> context.translate("T9PanelDnsMissing").formatted(result.name());
            case NO_ADDRESS -> context.line("T9PanelDnsNoAddress", result.detail());
            case REFUSED -> context.line("T9PanelDnsRefused", result.detail());
            case NO_ANSWER -> context.translate("T9PanelDnsNoAnswer").formatted(result.name());
            case BUSY -> context.translate("T9PanelDnsUpdateRunning");
            case ACCOUNT_INACTIVE -> inactive();
            case NOT_FOUND -> context.translate("otherSnackbarConfNoExist");
        };
        PanelDialogs.notify(refusal == null ? context.translate(doneKey) + " " + result.name() : refusal, refusal == null);
        final boolean changed = refusal == null || result.outcome() == CloudflareEntryService.Outcome.PARTIAL;
        if (changed) context.audit(action, idConf, idUser + " — " + result.name());
        return changed;
    }

    static boolean needsAttention(DnsEntry entry) {
        final SyncState state = entry.getInternalData().getSyncState();
        return state == SyncState.ERROR || state == SyncState.DESYNC;
    }

    private Checkbox verifiedBox(DnsEntry entry) {
        final Checkbox box = new Checkbox(entry.isDomainVerified());
        box.setAriaLabel(context.translate("T9PanelDnsFollow").formatted(entry.getSubDomainName()));
        box.addValueChangeListener(event -> {
            if (!event.isFromClient() || event.getValue() == null) return;
            context.attempt(() -> {
                save(entry, stored -> stored.setDomainVerified(event.getValue()));
                entry.setDomainVerified(event.getValue());
                if (!event.getValue()) all.setValue(false);
                PanelDialogs.notify(context.translate("otherSnackbarMAJreussite"), true);
            });
        });
        return box;
    }

    private void verifyAll(boolean verified) {
        context.attempt(() -> {
            for (DnsEntry entry : entries) {
                if (entry.isDomainVerified() == verified) continue;
                save(entry, stored -> stored.setDomainVerified(verified));
                entry.setDomainVerified(verified);
            }
            grid.setItems(entries);
            context.audit("dns.verify.all", idConf, idUser + " : " + verified);
            PanelDialogs.notify(context.translate(verified ? "otherSnackbarDomainAll" : "otherSnackbarDomainNever"), true);
        });
    }

    private Component ipSupportSelect(DnsEntry entry) {
        final Select<IpSupport> select = new Select<>();
        select.setItems(IpSupport.values());
        select.setItemLabelGenerator(context::label);
        select.setValue(entry.getIpSupport());
        select.setAriaLabel(context.line("registerTypeIp", entry.getSubDomainName()));
        select.setWidth("9rem");
        select.addValueChangeListener(event -> {
            if (!event.isFromClient() || event.getValue() == null || event.getValue() == entry.getIpSupport()) return;
            context.attempt(() -> {
                save(entry, stored -> stored.setIpSupport(event.getValue()));
                entry.setIpSupport(event.getValue());
                PanelDialogs.notify(context.translate("otherSnackbarMAJreussite"), true);
            });
        });
        return FormComponent.buildColumn(null, select);
    }

    /**
     * L'état de synchronisation d'une entrée, en badge : son texte, la couleur qui le répète —
     * accepté par le registrar, en cours, à reprendre.
     */
    private StatusBadge syncBadge(SyncState state) {
        if (state == null) return new StatusBadge("—", Tone.NEUTRAL);
        final Tone tone = switch (state) {
            case SYNCED -> Tone.SUCCESS;
            case ERROR, DESYNC -> Tone.ERROR;
            case STOPPED -> Tone.WARNING;
            case PENDING, PREPARING, RUNNING -> Tone.INFO;
            case IDLE, SKIPPED -> Tone.NEUTRAL;
        };
        return new StatusBadge(context.label(state), tone);
    }

    /**
     * Les gestes d'une ligne. Une entrée absente de la zone se recrée, les autres se règlent. Toutes se retirent
     * du suivi : celles que la zone contient reviendront, décochées, au prochain rechargement ; pour en garder une
     * sans la mettre à jour, décocher suffit.
     */
    private Component action(DnsEntry entry) {
        final boolean missing = entry.getInternalData().getSyncState() == SyncState.DESYNC;
        final HorizontalLayout actions = new HorizontalLayout(missing
                ? PanelDialogs.button(context.translate("T9PanelDnsRecreate"), () -> confirmRecreate(entry))
                : PanelDialogs.button(context.translate("T9PanelDnsSettings"), () -> openSettings(entry)), removal(entry));
        // l'un sous l'autre sur un écran étroit : côte à côte, la colonne figée cacherait le nom de l'entrée
        actions.setWrap(true);
        actions.getStyle().set("max-width", "max(7.5rem, 24vw)").set("gap", "var(--space-2)");
        return actions;
    }

    private Button removal(DnsEntry entry) {
        return PanelDialogs.button(context.translate("T9PanelDnsRemove"), () ->
                PanelDialogs.confirm(context, context.translate("T9PanelDnsRemove"),
                        context.translate("T9PanelDnsRemoveConfirm") + " " + entry.getSubDomainName(), () -> {
                            DnsConfigurationService.removeConfigurationDNS(idUser, idConf, entry.getIdSubDomain());
                            entries.remove(entry);
                            grid.setItems(entries);
                            context.audit("dns.remove", idConf, idUser + " — " + entry.getSubDomainName());
                            PanelDialogs.notify(context.translate("otherSnackbarDeleteValid") + " " + entry.getSubDomainName(), true);
                        }));
    }

    /** Relit l'entrée en base avant d'écrire : le moteur a pu la modifier depuis l'affichage. */
    private void save(DnsEntry shown, Consumer<DnsEntry> change) {
        final DnsEntry stored = getConfigurationDNS(idUser, idConf, shown.getIdSubDomain());
        if (stored == null) throw new IllegalStateException(context.translate("otherSnackbarConfNoExist"));
        change.accept(stored);
        DnsConfigurationService.addConfigurationDNS(idUser, idConf, stored);
    }

    static Component recordTags(List<RecordType> records) {
        final Div tags = Tags.createTagsListContainer();
        tags.getStyle().set("overflow-wrap", "anywhere").set("white-space", "normal");
        if (records != null) {
            for (RecordType record : records) {
                if (record.recordRef() == null || record.recordRef().isEmpty() || record.recordValue() == null || record.recordValue().isEmpty()) continue;
                tags.add(Tags.createTag(record.recordRef() + ": " + record.recordValue(), Tags.TagType.OTHER, null));
            }
        }
        return tags;
    }

    /** Ce que la recherche lit des enregistrements : une adresse retrouve ses entrées. */
    static String recordText(List<RecordType> records) {
        return records == null ? "" : records.stream()
                .map(record -> record.recordRef() + ": " + record.recordValue()).collect(Collectors.joining(" "));
    }

    private Component details(DnsEntry entry) {
        final Div tags = Tags.createTagsListContainer();
        tags.add(Tags.createTag(context.translate("registerSudomainId") + " " + entry.getIdSubDomain(), Tags.TagType.DOMAIN, null));
        tags.add(Tags.createTag(context.translate("registerDateCreated") + " " + time(entry.getDateCreated()), Tags.TagType.SECURE, null));
        tags.add(Tags.createTag(context.translate("registerLastRefresh") + " " + time(entry.getInternalData().getLastModified()), Tags.TagType.OTHER, null));
        if (entry.getInternalData().getLastError() != null) {
            tags.add(Tags.createTag(context.translate("registerLastError") + " " + entry.getInternalData().getLastError(), Tags.TagType.INSECURE, null));
        }
        tags.add(Tags.createTag(context.translate("registerTTL") + " " + T9EntryForm.ttlText(context, entry.getTtl()), Tags.TagType.OTHER, null));
        tags.add(Tags.createTag(context.line("T9PanelProxy", context.translate(entry.isProxied() ? "CsYes" : "CsNo")), Tags.TagType.OTHER, null));
        return tags;
    }

    private static String time(long epochMillis) {
        return epochMillis <= 0 ? "—" : PanelContext.formatTime(epochMillis);
    }

    // ---------------------------------------------------------------- suivi du moteur

    /**
     * Progression et gel pour cet utilisateur seulement : l'indicateur commun du moteur figeait toutes
     * les grilles dès qu'un seul utilisateur approchait de son échéance. Le gel se lève au tick qui suit
     * le cycle, quand l'échéance de l'utilisateur a été remise à zéro.
     */
    @Override
    public void onCountdownTick(Countdown snapshot) {
        final Long total = snapshot.totalSeconds().get(idUser);
        final Long remaining = snapshot.remainingSeconds().get(idUser);
        if (total == null || remaining == null || total <= 0) return;
        due = remaining <= 0;
        final int progress = (int) Math.max(0, Math.min(100, (total - remaining) * 100 / total));
        final boolean frozen = remaining <= T9ConfigStore.store().active(T9ConfigStore.DDNS_ENGINE).freezeSecondsFor(total);
        getUI().ifPresent(ui -> ui.access(() -> {
            grid.updateProgress(progress, frozen);
            grid.setEnabled(!frozen);
        }));
    }

    @Override
    public void onCycleStarted() {
        // un cycle ne traite que les comptes arrivés à échéance : celui d'un autre ne regarde pas cet écran
        if (!due) return;
        getUI().ifPresent(ui -> ui.access(() -> PanelDialogs.notify(context.translate("otherSnackbarSyncroCycle"), true)));
    }

    @Override
    public void onItemProcessed(String idDomain, DnsEntry item) {
        if (!idConf.equals(idDomain) || item == null) return;
        // le moteur envoie sa propre copie de l'entrée : la grille ne connaît que les siennes, et
        // rafraîchir la copie du moteur ne rafraîchissait rien
        getUI().ifPresent(ui -> ui.access(() -> entries.stream()
                .filter(entry -> entry.getIdSubDomain().equals(item.getIdSubDomain()))
                .findFirst()
                .ifPresent(own -> {
                    own.setInternalData(item.getInternalData());
                    own.setRecordTypeList(item.getRecordTypeList());
                    grid.update(own);
                })));
    }

    @Override
    public void onDomainFinished(String idDomain) {
        if (!idConf.equals(idDomain)) return;
        getUI().ifPresent(ui -> ui.access(() -> {
            fitColumns();
            if (!updating) return;
            updating = false;
            update.setEnabled(true);
            final long failing = entries.stream().filter(DnsEntry::isDomainVerified).filter(T9DnsGrid::needsAttention).count();
            PanelDialogs.notify(failing == 0 ? context.translate("T9PanelDnsUpdated")
                    : context.line("T9PanelOverviewFailing", failing), failing == 0);
        }));
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UpdateService.getInstanceUpdateService().addListener(this);
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        UpdateService.getInstanceUpdateService().removeListener(this);
        super.onDetach(detachEvent);
    }
}
