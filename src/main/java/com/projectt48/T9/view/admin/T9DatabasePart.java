package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.db.DbParam;
import com.projectt48.T9.records.H2ConnectionInfo;
import com.projectt48.T9.records.H2ConsoleSetting;
import com.projectt48.T9.service.T9ConfigStore;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.IntegerFieldRow;
import com.projectt48.vaadinUi.components.form.row.ToggleButtonRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;

/** La console web de la base H2 : marche, arrêt, port, ouverture au réseau (section {@code h2Console}). */
public final class T9DatabasePart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Span console = new Span();
    private final IntegerField port = new IntegerField();
    private final Checkbox allowOthers = new Checkbox();

    public T9DatabasePart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        final H2ConsoleSetting setting = context.store().active(T9ConfigStore.H2_CONSOLE);
        port.setMin(1);
        port.setMax(65535);
        port.setValue(setting.port());
        allowOthers.setValue(setting.allowOthers());

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("T9PanelH2Console")), console,
                rules.createRuleLabelLeft(context.line("T9PanelJdbcUrl", DbParam.jdbcUrl() + " — " + DbParam.user())),
                PanelDialogs.action(context.translate("T9PanelH2Credentials"), ButtonClass.buttonGrey, () ->
                        PanelDialogs.confirmTyped(context, context.translate("T9PanelH2Credentials"),
                                context.translate("T9PanelH2CredentialsConfirm"), context.translate("WordShow"), this::showCredentials)));
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("T9PanelH2Start"), ButtonClass.buttonGreen, () -> consoleGesture("h2.console.start", DbParam::startH2Console)),
                PanelDialogs.action(context.translate("T9PanelH2Stop"), ButtonClass.buttonRed, () -> consoleGesture("h2.console.stop", DbParam::stopH2Console)));
        form.add(new IntegerFieldRow(context.translate("T9PanelH2Port"), context.translate("T9PanelH2PortHelp"), port).setLabelPosition(LabelPosition.ASIDE),
                new ToggleButtonRow(context.translate("T9PanelH2AllowOthers"), context.translate("T9PanelH2AllowOthersHelp"), allowOthers).setLabelPosition(LabelPosition.ASIDE),
                new ButtonRow(ButtonClass.buttonGreen, new Button(context.translate("T9PanelSaveNow"), event -> saveConsole())));
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        final String url = DbParam.h2ConsoleUrl();
        console.setText(context.line("T9PanelH2Console",
                url == null ? context.translate("T9PanelEngineStopped") : context.translate("T9PanelEngineRunning") + " — " + url));
    }

    private void showCredentials() {
        final H2ConnectionInfo info = DbParam.connectionInfo();
        context.audit("h2.credentials.show", "database", "console");
        PanelDialogs.showText(context, context.translate("T9PanelH2Credentials"),
                String.join("\n", context.line("T9PanelH2Console", info.webUrl()),
                        context.line("T9PanelJdbcDriver", info.driver()),
                        context.line("T9PanelJdbcUrl", info.jdbcUrl()),
                        context.line("T9PanelJdbcUser", info.user()),
                        context.line("T9PanelJdbcPassword", info.password())));
    }

    private void consoleGesture(String action, Runnable gesture) {
        context.attempt(() -> {
            gesture.run();
            context.audit(action, "h2Console", "console");
            refresh();
        });
    }

    private void saveConsole() {
        if (port.isEmpty()) return;
        context.attempt(() -> {
            context.store().activate(T9ConfigStore.H2_CONSOLE, new H2ConsoleSetting(port.getValue(), allowOthers.getValue()),
                    ApplyMode.HOT, context.currentActor(), "console");
            PanelDialogs.notify(context.translate("T9PanelSaved"), true);
            refresh();
        });
    }
}
