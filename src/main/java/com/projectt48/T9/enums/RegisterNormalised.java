package com.projectt48.T9.enums;

import com.projectt48.T9.interfaces.ConfigurationService;
import com.projectt48.T9.model.RegisterString;
import com.projectt48.T9.service.CloudflareConfigService; // Ton implémentation Cloudflare

import java.util.HashMap;

public enum RegisterNormalised {

    // Chaque élément de l'enum implémente sa propre version de la méthode abstraite
    CloudFlare(new RegisterString("7ac024ff-def6-4f31-8ba3-0fb14426446c", "CloudFlare", "fa-cloudflare")) {
        @Override
        public ConfigurationService<?> createServiceInstance() {
            return new CloudflareConfigService();
        }
    };

    private static final HashMap<String, RegisterNormalised> map = new HashMap<>();

    static {
        for (RegisterNormalised item : RegisterNormalised.values()) {
            if (item.getValue() != null && item.getValue().getIdRegister() != null) {
                map.put(item.getValue().getIdRegister(), item);
            }
        }
    }

    private final RegisterString value;

    RegisterNormalised(RegisterString i) {
        this.value = i;
    }

    public static RegisterNormalised fromIdRegister(String idRegister) {
        if (idRegister == null) return null;
        return map.get(idRegister);
    }

    public static RegisterString fromIdRegisterToModel(String idRegister) {
        RegisterNormalised enumItem = map.get(idRegister);
        return (enumItem != null) ? enumItem.getValue() : null;
    }

    /**
     * MÉTHODE ABSTRAITE : Supprime définitivement les blocs "switch/case" dans ton gestionnaire.
     * Chaque futur fournisseur (ex: OVH, AWS) retournera ici son propre service.
     */
    public abstract ConfigurationService<?> createServiceInstance();

    public RegisterString getValue() {
        return value;
    }
}