package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.enums.CommonDir;
import com.projectt48.T9.projectfiles.ProjectFiles;
import com.projectt48.T9.records.BackupSetting;
import com.projectt48.T9.service.BackupScheduler;
import com.projectt48.T9.service.BackupService;
import com.projectt48.T9.service.BackupService.Backup;
import com.projectt48.T9.service.BackupService.Origin;
import com.projectt48.T9.service.BackupService.UnreadableBackupException;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.T9.view.panel.PanelDownload;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.ImportRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.form.row.ToggleButtonRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.TreeSet;

/**
 * Les sauvegardes chiffrées de la base : en faire une, la télécharger, en déposer une, restaurer,
 * supprimer — et la sauvegarde planifiée (section {@code backup}, à chaud).
 *
 * <p>Déposer un fichier ne restaure rien : il rejoint la liste, et se restaure de là comme les autres.
 */
public final class T9BackupsPart extends Composite<VerticalLayout> {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<Integer> INTERVALS = List.of(6, 12, 24, 48, 168);

    private final PanelContext context;
    private final GridTable<Backup> backups;
    private final Span last = new Span();
    private final Span next = new Span();
    private final Checkbox enabled = new Checkbox();
    private final Select<Integer> interval = new Select<>();
    private final IntegerField keep = new IntegerField();

    public T9BackupsPart(PanelContext context) {
        this.context = context;
        this.backups = context.table();
        getContent().setPadding(false);

        backups.addDynamicColumn(context.translate("CsColDate"), backup -> backup.at().format(DATE_TIME));
        backups.addDynamicColumn(context.translate("T9PanelBackupOrigin"), backup -> context.label(backup.origin()));
        backups.addDynamicColumn(context.translate("CsColSize"),
                backup -> context.translate("CsKilobytes").formatted(Math.max(1, backup.size() / 1024)), "90px");
        backups.addComponentColumn(context.translate("CsColActions"), this::actions);
        backups.setEmptyState(EmptyState.builder(context.translate("T9PanelBackupsEmpty")).compact(true).build());

        final BackupSetting setting = BackupScheduler.setting();
        enabled.setValue(setting.enabled());
        final TreeSet<Integer> intervals = new TreeSet<>(INTERVALS);
        intervals.add(setting.everyHours());
        interval.setItems(intervals);
        interval.setItemLabelGenerator(this::intervalText);
        interval.setValue(setting.everyHours());
        keep.setMin(1);
        keep.setMax(365);
        keep.setValue(setting.keep());

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelBackups")),
                rules.createRuleLabelLeft(context.translate("T9PanelBackupHelp").formatted(
                        ProjectFiles.project().folder(CommonDir.configurationDb))),
                PanelDialogs.action(context.translate("T9PanelBackupNow"), ButtonClass.buttonGreen, () -> context.attempt(() -> {
                    final Path file = BackupService.create(Origin.MANUAL, context.currentActor());
                    PanelDialogs.notify(context.translate("T9PanelBackupDone") + " " + file.getFileName(), true);
                    refresh();
                })),
                backups,
                ImportRow.builder(new String[]{BackupService.EXTENSION}, this::importBackup)
                        .label(context.translate("T9PanelBackupImport"))
                        .icon(PanelDialogs.uploadIcon())
                        .buttonText(context.translate("CsChooseFile"))
                        .dropText(context.translate("CsDropFile"))
                        .confirm(context.translate("T9PanelBackupImport"), context.translate("T9PanelBackupImportConfirm"),
                                context.translate("CsConfirm"), context.translate("CsCancel"))
                        .messages(context.translate("T9PanelBackupImported"), context.translate("CsActionFailed") + " —",
                                context.translate("CsFileRejected"))
                        .build(),
                rules.createRuleGuideLine(),
                rules.createTitle(context.translate("T9PanelBackupSchedule")),
                new SpecSheet()
                        .add(context.translate("T9PanelBackupLast"), () -> List.of(last))
                        .add(context.translate("T9PanelBackupNext"), () -> List.of(next)),
                new ToggleButtonRow(context.translate("T9PanelBackupEnabled"), context.translate("T9PanelBackupEnabledHelp"), enabled).setLabelPosition(LabelPosition.ASIDE),
                new SelectRow<>(context.translate("T9PanelBackupInterval"), interval).setLabelPosition(LabelPosition.ASIDE),
                new IntegerFieldRow(context.translate("T9PanelBackupKeep"), context.translate("T9PanelBackupKeepHelp"), keep).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> save())));
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        context.attempt(() -> {
            backups.setItems(BackupService.list());
            final BackupSetting setting = BackupScheduler.setting();
            last.setText(BackupScheduler.failure()
                    .map(reason -> context.line("T9PanelBackupFailed", reason))
                    .or(() -> BackupService.lastScheduled().map(DATE_TIME::format))
                    .orElse(context.translate("T9PanelOverviewNever")));
            next.setText(!setting.enabled() ? context.translate("T9PanelBackupNotScheduled")
                    : BackupScheduler.next(setting).filter(LocalDateTime.now()::isBefore).map(DATE_TIME::format)
                            .orElse(context.translate("T9PanelBackupSoon")));
        });
    }

    private HorizontalLayout actions(Backup backup) {
        final String actor = context.currentActor();
        return new HorizontalLayout(
                PanelDownload.button(context.translate("CsDownload"), backup.name(), "application/octet-stream",
                        () -> BackupService.download(backup.file(), actor)),
                PanelDialogs.button(context.translate("CsRestore"), () -> PanelDialogs.confirm(context, context.translate("CsRestore"),
                        context.translate("T9PanelRestoreConfirm") + " " + backup.name(), () -> restore(backup))),
                PanelDialogs.button(context.translate("CsDelete"), () -> PanelDialogs.confirm(context, context.translate("CsDelete"),
                        context.translate("CsDeleteFileConfirm").formatted(backup.name()), () -> {
                            BackupService.delete(backup.file(), context.currentActor());
                            PanelDialogs.notify(context.translate("CsDeleted") + " " + backup.name(), true);
                            refresh();
                        })));
    }

    private void restore(Backup backup) {
        try {
            BackupService.restore(backup.file(), context.currentActor());
            PanelDialogs.notify(context.translate("T9PanelRestored") + " " + backup.name(), true);
        } catch (UnreadableBackupException e) {
            throw new IllegalStateException(context.translate("T9PanelBackupUnreadable"), e);
        } finally {
            refresh();
        }
    }

    private void importBackup(File received, String name) {
        try {
            BackupService.importFrom(received.toPath(), name, context.currentActor());
        } catch (UnreadableBackupException e) {
            throw new IllegalStateException(context.translate("T9PanelBackupUnreadable"), e);
        }
        refresh();
    }

    private void save() {
        if (keep.isEmpty()) return;
        context.attempt(() -> {
            context.store().activate(T9ConfigStore.BACKUP, new BackupSetting(enabled.getValue(), interval.getValue(), keep.getValue()),
                    ApplyMode.HOT, context.currentActor(), "console");
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
            refresh();
        });
    }

    private String intervalText(int hours) {
        if (hours == 24) return context.translate("T9PanelBackupEveryDay");
        return hours % 24 == 0 ? context.translate("T9PanelBackupEveryDays").formatted(hours / 24)
                : context.translate("T9PanelBackupEveryHours").formatted(hours);
    }
}
