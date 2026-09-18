package com.projectt48.T9.view.admin;

import com.projectt48.T9.configstore.ConfigStore;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.view.panel.PanelContext;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * Les comptes proposés par les pages qui travaillent sur les données d'un utilisateur : le compte
 * connecté d'abord — il peut ne pas encore être utilisateur du service —, puis tous les utilisateurs
 * connus du service.
 */
final class T9UserSelect {

    private T9UserSelect() {
    }

    static List<String> users(PanelContext context) {
        final LinkedHashSet<String> users = new LinkedHashSet<>();
        final String actor = context.currentActor();
        if (actor != null && !actor.isBlank() && !ConfigStore.ACTOR_SYSTEM.equals(actor)) users.add(actor);
        ServiceUserService.getAllUsers().stream().map(ServiceUser::idUser).forEach(users::add);
        return List.copyOf(users);
    }
}
