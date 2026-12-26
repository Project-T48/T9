package com.projectt48.T9.view.admin;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.ExtraFeature;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.DnsConfigurationService;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.tags.Tags;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;
import static com.projectt48.T9.service.DnsConfigurationService.getConfigurationDNS;

/**
 * Les entrées DNS d'une configuration de domaine, modifiables : suivi de chaque sous-domaine, type
 * d'adresse mis à jour, et suivi en direct du moteur — progression du cycle, lignes rafraîchies à
 * mesure qu'elles sont traitées, grille figée pendant la préparation et la mise à jour.
 */
public final class T9DnsGrid extends Composite<VerticalLayout> implements UpdateServiceListener {

    private final PanelContext context;
    private final String idUser;
    private final String idConf;
    private final GridTable<DnsEntry> grid;
    private final List<DnsEntry> entries;

    public T9DnsGrid(PanelContext context, String idUser, String idConf) {
        this.context = context;
        this.grid = context.table();
        this.idUser = idUser;
        this.idConf = idConf;
        getContent().setPadding(false);
        getContent().setSpacing(false);
        getContent().setWidthFull();

        final DnsList list = getAllConfigurationDNS(idUser, idConf);
        this.entries = list == null ? new ArrayList<>() : list.getDnsList();
        // ce qui demande un geste d'abord
        entries.sort(Comparator.comparing(entry -> !needsAttention(entry.getInternalData().getSyncState())));

        final Checkbox all = new Checkbox(!entries.isEmpty() && entries.stream().allMatch(DnsEntry::isDomainVerified));
        all.addValueChangeListener(event -> {
            if (event.isFromClient() && event.getValue() != null) verifyAll(event.getValue());
        });
        grid.addComponentColumnWithCustomHeader(all, entry -> verifiedBox(entry, all));
        grid.addComponentColumn(context.translate("registerTypeIp"), this::ipSupportSelect);
        grid.addDynamicColumn(context.translate("registerSubDomainName"), DnsEntry::getSubDomainName);
        grid.addComponentColumn(context.translate("registerType"), entry -> recordTags(entry.getRecordTypeList()));
        grid.addComponentColumn(context.translate("registerState"), entry -> syncBadge(entry.getInternalData().getSyncState()));
        grid.addDynamicColumn(context.translate("registerLastRefresh"), entry -> time(entry.getInternalData().getLastModified()));
        grid.addComponentColumn(context.translate("CsColActions"), this::removeButton);
        grid.setSearchable(true);
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelDnsEmpty")).compact(true).build());
        grid.enableFullWidthRow(this::details);
        grid.setItems(entries);
        getContent().add(grid);
    }

    private static boolean needsAttention(SyncState state) {
        return state == SyncState.ERROR || state == SyncState.DESYNC;
    }

    private Checkbox verifiedBox(DnsEntry entry, Checkbox all) {
        final Checkbox box = new Checkbox(entry.isDomainVerified());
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
     * Retire une entrée du suivi. Elle reviendra si les entrées de la zone sont rechargées depuis le
     * registrar — au changement de jeton ; pour la laisser en place sans la mettre à jour, décocher
     * suffit.
     */
    private Component removeButton(DnsEntry entry) {
        return PanelDialogs.button(context.translate("T9PanelDnsRemove"), () ->
                PanelDialogs.confirm(context, context.translate("T9PanelDnsRemove"),
                        context.translate("T9PanelDnsRemoveConfirm") + " " + entry.getSubDomainName(), () -> {
                            try {
                                DnsConfigurationService.removeConfigurationDNS(idUser, idConf, entry.getIdSubDomain());
                            } catch (Exception e) {
                                throw new IllegalStateException(e.getMessage(), e);
                            }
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

    private Component recordTags(List<RecordType> records) {
        final Div tags = Tags.createTagsListContainer();
        if (records != null) {
            for (RecordType record : records) {
                if (record.recordRef() == null || record.recordRef().isEmpty() || record.recordValue() == null || record.recordValue().isEmpty()) continue;
                tags.add(Tags.createTag(record.recordRef() + ": " + record.recordValue(), Tags.TagType.OTHER, null));
            }
        }
        return tags;
    }

    private Component details(DnsEntry entry) {
        final Div tags = Tags.createTagsListContainer();
        tags.add(Tags.createTag(context.translate("registerSudomainId") + " " + entry.getIdSubDomain(), Tags.TagType.DOMAIN, null));
        tags.add(Tags.createTag(context.translate("registerDateCreated") + " " + time(entry.getDateCreated()), Tags.TagType.SECURE, null));
        if (entry.getInternalData().getLastError() != null) {
            tags.add(Tags.createTag(context.translate("registerLastError") + " " + entry.getInternalData().getLastError(), Tags.TagType.INSECURE, null));
        }
        tags.add(Tags.createTag(context.translate("registerTTL") + " " + entry.getTtl(), Tags.TagType.OTHER, null));
        if (entry.getExtraFeatures() != null) {
            for (ExtraFeature feature : entry.getExtraFeatures()) {
                tags.add(Tags.createTag(feature.getFeatureName() + " : " + feature.getFeatureValue(), Tags.TagType.OTHER, null));
            }
        }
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
        final int progress = (int) Math.max(0, Math.min(100, (total - remaining) * 100 / total));
        final boolean frozen = remaining <= T9ConfigStore.store().active(T9ConfigStore.DDNS_ENGINE).freezeSecondsFor(total);
        getUI().ifPresent(ui -> ui.access(() -> {
            grid.updateProgress(progress, frozen);
            grid.setEnabled(!frozen);
        }));
    }

    @Override
    public void onCycleStarted() {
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
                    grid.update(own);
                })));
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
