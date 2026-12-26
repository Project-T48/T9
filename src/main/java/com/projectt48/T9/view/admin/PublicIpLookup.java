package com.projectt48.T9.view.admin;

import com.projectt48.T9.service.ServiceUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.function.SerializableConsumer;

/** La recherche de l'adresse publique : les fournisseurs peuvent mettre plusieurs secondes à répondre, l'écran n'attend pas. */
final class PublicIpLookup {

    private PublicIpLookup() {
    }

    /**
     * @param idUser le compte dont les fournisseurs sont interrogés
     * @param found  reçoit l'adresse dans le fil de l'écran, ou {@code null} si aucun fournisseur n'en donne
     */
    static void start(UI ui, String idUser, boolean ipv4, SerializableConsumer<String> found) {
        Thread.ofVirtual().name("public-ip-lookup").start(() -> {
            final String address = new ServiceUtil().fetchPublicIp(idUser, ipv4);
            try {
                ui.access(() -> found.accept(address));
            } catch (UIDetachedException closed) {
                // la page a été quittée avant la réponse des fournisseurs : rien à afficher
            }
        });
    }
}
