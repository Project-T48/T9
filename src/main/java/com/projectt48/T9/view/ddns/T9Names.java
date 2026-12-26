package com.projectt48.T9.view.ddns;

import com.projectt48.T10.api.Accounts;
import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.context.AccountBootstrap;
import com.projectt48.T9.context.I18n;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.function.SerializableFunction;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Le nom lisible de ce que la console désigne par un identifiant : comptes, sections de configuration,
 * auteurs et cibles de l'audit. Les données gardent les identifiants ; seul l'affichage change.
 */
public final class T9Names {

    /** Les mots que T9 écrit lui-même dans l'audit et les révisions, traduits sous {@code Name_<mot>}. */
    public static final Set<String> WORDS = Set.of("server", "ddnsEngine", "networkDetector", "ipProviders", "h2Console", "backup",
            "alert", "engine", "database", "process", ConfigStore.ACTOR_SYSTEM, ConfigStore.ACTOR_BOOT, ConfigStore.ACTOR_FILE);

    private T9Names() {
    }

    public static String of(String id) {
        if (id == null || id.isBlank()) return "—";
        return WORDS.contains(id) ? I18n.translate(I18n.Bundle.general, "Name_" + id) : user(id);
    }

    /** Le nom du compte dans T10 ; son identifiant si T10 ne le connaît pas ou ne répond pas. */
    public static String user(String idUser) {
        try {
            return Accounts.getUsername(AccountBootstrap.realmId(), idUser);
        } catch (RuntimeException unavailable) {
            return idUser;
        }
    }

    /**
     * La colonne des comptes : le nom, que la recherche du tableau trouve, et l'identifiant au survol —
     * c'est lui que portent les journaux et la base. Un nom n'est demandé qu'une fois à T10 : certains
     * tableaux se redessinent chaque seconde.
     */
    public static <T> void userColumn(PanelContext context, GridTable<T> table, SerializableFunction<T, String> idUser) {
        final Map<String, String> names = new HashMap<>();
        table.addDynamicColumn(context.translate("T9PanelColUser"), row -> names.computeIfAbsent(idUser.apply(row), T9Names::user));
        table.getGrid().getColumns().getLast().setTooltipGenerator(idUser::apply);
    }

    /**
     * Propose les comptes d'une page qui travaille sur les données d'un utilisateur, et choisit celui de
     * l'adresse ou le premier : le compte connecté d'abord — il peut ne pas encore être utilisateur du
     * service —, puis tous les utilisateurs connus du service.
     */
    public static void fill(PanelContext context, Select<String> select) {
        final LinkedHashSet<String> users = new LinkedHashSet<>();
        final String actor = context.currentActor();
        if (actor != null && !actor.isBlank() && !ConfigStore.ACTOR_SYSTEM.equals(actor)) users.add(actor);
        ServiceUserService.getAllUsers().stream().map(ServiceUser::idUser).forEach(users::add);

        select.setItemLabelGenerator(T9Names::user);
        select.setItems(List.copyOf(users));
        context.opening(T9PanelContext.ACCOUNT, users).ifPresent(select::setValue);
    }
}
