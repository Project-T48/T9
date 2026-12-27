package com.projectt48.T9.view.ddns;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.RecordType;
import com.projectt48.T9.service.CloudflareConfigService;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.SettingService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.dynamicpanel.DynamicPanel;
import com.projectt48.vaadinUi.components.dynamicpanel.PanelStep;
import com.projectt48.vaadinUi.components.dynamicpanel.StepBreadcrumb;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.function.SerializableConsumer;

import java.util.List;
import java.util.stream.Collectors;

/**
 * L'ajout d'un domaine en trois étapes : les identifiants de la zone, le choix des entrées à suivre, un
 * résumé. Rien n'est enregistré avant la dernière.
 *
 * <p>Un domaine s'ajoutait d'un coup, toutes ses entrées suivies : la première mise à jour remplaçait
 * l'adresse de chacune, même de celles qui mènent à un autre serveur.
 */
final class CloudflareDomainWizard extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final String idUser;
    private final SerializableConsumer<String> created;
    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private final DynamicPanel<PanelStep> steps;
    /** La zone lue à la première étape, avec les choix faits à la deuxième ; {@code null} avant. */
    private CloudflareConfigService.Zone zone;

    /** @param created reçoit l'identifiant de la configuration, une fois le domaine enregistré */
    CloudflareDomainWizard(PanelContext context, String idUser, SerializableConsumer<String> created) {
        this.context = context;
        this.idUser = idUser;
        this.created = created;
        getContent().setPadding(false);

        final CloudflareRegisterForm identifiers = new CloudflareRegisterForm(RegisterNormalised.CloudFlare.getValue().getIdRegister());
        identifiers.setFormSubmitListener(this::read);
        steps = DynamicPanel.of(StepBreadcrumb.builder().stepNumbers(true).access(StepBreadcrumb.StepAccess.VISITED).build(),
                PanelStep.of(context.translate("T9PanelAddIdentifiers"), icon("key"), identifiers),
                // refaites à chaque visite : elles montrent la zone lue en dernier
                PanelStep.lazy(context.translate("T9PanelDns"), icon("sitemap"), this::entries).cache(false),
                PanelStep.lazy(context.translate("T9PanelAddSummary"), icon("clipboard-check"), this::summary).cache(false));
        steps.setHeaderMode(DynamicPanel.HeaderMode.STATIC);
        getContent().add(steps);
    }

    private static FontAwesomeIcon icon(String name) {
        return FontAwesomeIcon.of(FontAwesomeStyle.SOLID, name);
    }

    private void read(CloudflareConf identifiers) {
        context.attempt(() -> {
            final CloudflareConfigService.Zone read = cloudflare.read(idUser, identifiers.getZoneId(), identifiers.getTokenAuth());
            switch (read.outcome()) {
                case READ -> {
                    zone = read;
                    steps.navigateNext();
                }
                case ALREADY_EXISTS -> PanelDialogs.notify(context.translate("otherSnackbarConfExists"), false);
                default -> PanelDialogs.notify(context.translate("otherSnackbarErrorIdentifier"), false);
            }
        });
    }

    // ---------------------------------------------------------------- les entrées à suivre

    private Component entries() {
        final List<DnsEntry> entries = zone.records().getDnsList();
        final GridTable<DnsEntry> table = context.table();
        final Checkbox all = new Checkbox(!entries.isEmpty() && entries.stream().allMatch(DnsEntry::isDomainVerified));
        all.setAriaLabel(context.translate("T9PanelDnsFollowAll"));
        all.addValueChangeListener(event -> {
            if (!event.isFromClient()) return;
            entries.forEach(entry -> entry.setDomainVerified(event.getValue()));
            table.setItems(entries);
        });
        table.addComponentColumnWithCustomHeader(all, entry -> {
            final Checkbox followed = new Checkbox(entry.isDomainVerified());
            followed.setAriaLabel(context.translate("T9PanelDnsFollow").formatted(entry.getSubDomainName()));
            followed.addValueChangeListener(event -> {
                entry.setDomainVerified(event.getValue());
                if (!event.getValue()) all.setValue(false);
            });
            return followed;
        });
        table.addDynamicColumn(context.translate("registerSubDomainName"), DnsEntry::getSubDomainName);
        table.addComponentColumn(context.translate("registerType"), entry -> T9DnsGrid.recordTags(entry.getRecordTypeList()),
                entry -> T9DnsGrid.recordText(entry.getRecordTypeList()));
        table.addComponentColumn(context.translate("registerTypeIp"), this::families);
        table.setSearchable(true);
        table.setEmptyState(EmptyState.builder(context.translate("T9PanelDnsEmpty")).compact(true).build());
        table.setItems(entries);

        final FormComponent form = new FormComponent();
        form.add(Callout.builder(Tone.WARNING, context.translate("T9PanelAddEntriesHelp")).build(), table);
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelAddBack"), ButtonClass.buttonGrey, steps::navigatePrevious),
                PanelDialogs.action(context.translate("T9PanelAddNext"), ButtonClass.buttonBlue, () -> context.attempt(steps::navigateNext)));
        return form;
    }

    /** Le choix n'existe que si l'entrée a les deux adresses. */
    private Component families(DnsEntry entry) {
        if (entry.getRecordTypeList().stream().map(RecordType::recordRef).distinct().count() < 2) {
            return new Span(context.label(entry.getIpSupport()));
        }
        final Select<IpSupport> select = new Select<>();
        select.setItems(IpSupport.values());
        select.setItemLabelGenerator(context::label);
        select.setValue(entry.getIpSupport());
        select.setAriaLabel(context.line("registerTypeIp", entry.getSubDomainName()));
        select.addValueChangeListener(event -> entry.setIpSupport(event.getValue()));
        return FormComponent.buildColumn(null, select);
    }

    // ---------------------------------------------------------------- le résumé

    private Component summary() {
        final List<DnsEntry> entries = zone.records().getDnsList();
        final List<DnsEntry> followed = entries.stream().filter(DnsEntry::isDomainVerified).toList();
        final SpecSheet facts = new SpecSheet()
                .add(context.translate("T9PanelDomain"), zone.records().getNameDomain())
                .add(context.translate("T9PanelColZone"), zone.conf().getZoneId())
                .add(context.translate("T9PanelOverviewFollowed"), followed.isEmpty() ? context.translate("T9PanelOverviewNoneFollowed")
                        : followed.stream().map(DnsEntry::getSubDomainName).collect(Collectors.joining(", ")))
                .add(context.translate("T9PanelOverviewIgnored"), String.valueOf(entries.size() - followed.size()))
                .add(context.translate("T9PanelAddFirstUpdate"), firstUpdate(followed.isEmpty()));

        final FormComponent form = new FormComponent();
        form.add(facts);
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelAddBack"), ButtonClass.buttonGrey, steps::navigatePrevious),
                PanelDialogs.action(context.translate("T9PanelAddConfirm"), ButtonClass.buttonGreen, this::create));
        return form;
    }

    private String firstUpdate(boolean nothingFollowed) {
        if (nothingFollowed) return "—";
        if (ServiceUserService.getUserStatus(idUser) != UserServiceStatus.userEnabled) return context.translate("T9PanelAddUpdateInactive");
        return context.translate(SettingService.getConfigurationSetting(idUser).isFirstRunRunning()
                ? "T9PanelAddUpdateNow" : "T9PanelAddUpdateLater");
    }

    private void create() {
        context.attempt(() -> {
            final CloudflareConfigService.Result result = cloudflare.create(idUser, zone);
            if (result.outcome() == CloudflareConfigService.Outcome.CREATED) created.accept(result.idConf());
            else PanelDialogs.notify(context.translate("otherSnackbarConfExists"), false);
        });
    }
}
