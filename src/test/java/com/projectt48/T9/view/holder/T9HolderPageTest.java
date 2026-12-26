package com.projectt48.T9.view.holder;

import com.projectt48.T10.enums.RouteAccess;
import com.projectt48.T10.interfaces.AccountRealm;
import com.projectt48.T10.interfaces.RequiredPermission;
import com.projectt48.T9.realm.T9;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelEntry;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** L'espace du titulaire : ses adresses, qui sont dans des favoris, et qui peut y entrer. */
class T9HolderPageTest {

    private static final List<String> ADDRESSES = List.of("mes-domaines", "mes-domaines/entrees-dns",
            "mes-domaines/historique", "mes-domaines/preferences");

    @Test
    void everyPageKeepsItsAddress() {
        assertEquals("mes-domaines/:page?", T9HolderCenter.class.getAnnotation(Route.class).value());
        assertEquals(ADDRESSES, Stream.of(T9HolderPage.values()).map(T9HolderPage::address).toList());
        assertEquals(ADDRESSES, T9HolderPage.entries().stream()
                .map(entry -> PanelEntry.address(T9HolderCenter.ROUTE, entry.path(), entry.pages().getFirst().path())).toList());
    }

    @Test
    void anySignedInAccountEntersAndNobodyElse() {
        final AccountRealm access = T9HolderCenter.class.getAnnotation(AccountRealm.class);
        assertEquals(RouteAccess.PRIVATE, access.access());
        assertEquals(T9.class, access.valueRealm());
        assertFalse(access.anyRealm() || access.allowPendingTwoFactor());
        assertFalse(T9HolderCenter.class.isAnnotationPresent(RequiredPermission.class));
    }

    @Test
    void withoutAConnectedAccountNoPageIsBuilt() {
        for (PanelEntry entry : T9HolderPage.entries()) {
            assertThrows(IllegalStateException.class, () -> entry.pages().getFirst().factory().apply(context(false)), entry.titleKey());
        }
    }

    @Test
    void aHolderNeverReadsAQueryOfTheDataBase() {
        final SQLException sql = new SQLException("Table inconnue; SQL statement: SELECT secret");
        final RuntimeException wrapped = new IllegalStateException("réglage non enregistré : " + sql.getMessage(), sql);
        final RuntimeException said = new IllegalStateException("rechargez la zone", wrapped);

        assertEquals("[CsStoreUnavailable]", context(false).reason(wrapped));
        assertEquals("rechargez la zone", context(false).reason(said));
        assertEquals(wrapped.getMessage(), context(true).reason(wrapped));
    }

    private static PanelContext context(boolean forOperators) {
        return new PanelContext(null, null, null, key -> "[" + key + "]", () -> "alice", id -> id, null, List.of(), forOperators, QueryParameters.empty());
    }
}
