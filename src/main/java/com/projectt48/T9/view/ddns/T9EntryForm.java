package com.projectt48.T9.view.ddns;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.CheckboxRow;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.function.SerializableBiConsumer;

import java.io.Serializable;
import java.util.List;
import java.util.TreeSet;

/** Le formulaire qui crée une entrée DNS, ou qui règle le TTL et le proxy d'une entrée existante. */
final class T9EntryForm extends Composite<VerticalLayout> {

    /** En secondes, les durées que propose Cloudflare ; 0 : automatique. */
    private static final List<Integer> TTLS = List.of(0, 60, 120, 300, 600, 900, 1800, 3600, 7200, 18_000, 43_200, 86_400);

    /** Reçoit une demande de création. */
    interface Creation extends Serializable {
        void create(String name, IpSupport families, int ttl, boolean proxied);
    }

    private final PanelContext context;
    private final Select<Integer> ttl = new Select<>();
    private final Checkbox proxied = new Checkbox();
    private final FormComponent form = new FormComponent(LabelPosition.ASIDE);

    private T9EntryForm(PanelContext context, int currentTtl, boolean currentProxied) {
        this.context = context;
        getContent().setPadding(false);
        // une zone peut porter une durée que cette liste ne propose pas
        final TreeSet<Integer> choices = new TreeSet<>(TTLS);
        choices.add(automaticOr(currentTtl));
        ttl.setItems(choices);
        ttl.setItemLabelGenerator(seconds -> ttlText(context, seconds));
        ttl.setValue(automaticOr(currentTtl));
        proxied.addValueChangeListener(event -> {
            if (event.getValue()) ttl.setValue(0);
            ttl.setEnabled(!event.getValue());
        });
        proxied.setValue(currentProxied);
    }

    static T9EntryForm toCreate(PanelContext context, String zone, IpSupport families, Creation creation) {
        final T9EntryForm entry = new T9EntryForm(context, 0, false);
        final TextField name = new TextField();
        name.setWidthFull();
        final Span suffix = new Span("." + zone);
        // un nom de domaine long ne prend pas la place de ce qui se saisit
        suffix.getStyle().set("max-width", "9rem").set("overflow", "hidden").set("text-overflow", "ellipsis").set("white-space", "nowrap");
        name.setSuffixComponent(suffix);
        name.setAutofocus(true);
        final Select<IpSupport> addresses = new Select<>();
        addresses.setItems(IpSupport.values());
        addresses.setItemLabelGenerator(context::label);
        addresses.setValue(families);

        entry.form.add(new Rules().createRuleLabelLeft(context.translate("T9PanelDnsCreateHelp")),
                new TextFieldRow(context.translate("registerSubDomainName"), context.translate("T9PanelDnsNameHelp").formatted(zone), name),
                new SelectRow<>(context.translate("registerTypeIp"), addresses));
        entry.finish("T9PanelDnsCreate", () -> creation.create(name.getValue(), addresses.getValue(), entry.ttl.getValue(), entry.proxied.getValue()));
        return entry;
    }

    static T9EntryForm toChange(PanelContext context, DnsEntry current, SerializableBiConsumer<Integer, Boolean> change) {
        final T9EntryForm entry = new T9EntryForm(context, current.getTtl(), current.isProxied());
        entry.form.add(new Rules().createRuleLabelLeft(context.translate("T9PanelDnsSettingsHelp")));
        entry.finish("CsApply", () -> change.accept(entry.ttl.getValue(), entry.proxied.getValue()));
        return entry;
    }

    private void finish(String submitKey, Runnable submit) {
        final Button button = new Button(context.translate(submitKey));
        form.add(new CheckboxRow(context.translate("T9PanelProxy"), context.translate("T9PanelProxyHelp"), proxied),
                new SelectRow<>(context.translate("T9PanelTtl"), context.translate("T9PanelTtlHelp"), ttl),
                new ButtonRow(ButtonClass.buttonGreen, button));
        form.setSubmitButton(button);
        form.addSubmitListener(event -> submit.run());
        getContent().add(form);
    }

    /** Le modèle dit 0 quand rien n'est précisé, Cloudflare dit 1 : pour qui lit, c'est la même chose. */
    private static int automaticOr(int seconds) {
        return seconds <= 1 ? 0 : seconds;
    }

    static String ttlText(PanelContext context, int seconds) {
        if (automaticOr(seconds) == 0) return context.translate("T9PanelTtlAuto");
        if (seconds % 3600 == 0) return seconds / 3600 + " h";
        return seconds % 60 == 0 ? seconds / 60 + " min" : seconds + " s";
    }
}
