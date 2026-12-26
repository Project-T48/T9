package com.projectt48.T9.records;

import com.projectt48.T9.enums.IpSupport;

/**
 * Une adresse publique de la machine, et le temps qu'elle a duré.
 *
 * @param family   {@link IpSupport#IPV4} ou {@link IpSupport#IPV6}
 * @param since    première fois qu'un fournisseur l'a donnée, en millisecondes epoch
 * @param lastSeen dernière fois
 */
public record PublicAddress(IpSupport family, String address, long since, long lastSeen) {
}
