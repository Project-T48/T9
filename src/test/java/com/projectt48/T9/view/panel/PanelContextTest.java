package com.projectt48.T9.view.panel;

import com.projectt48.T9.view.ddns.T9PanelContext;
import com.vaadin.flow.router.QueryParameters;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ce qu'une page retrouve de son adresse. */
class PanelContextTest {

    private static final List<String> OFFERED = List.of("zone-a", "zone-b");

    @Test
    void theAddressChoosesOnlyAmongWhatThePageOffers() {
        assertEquals(Optional.of("zone-b"), opening("domaine=zone-b", OFFERED));
        assertEquals(Optional.of("zone-b"), opening("compte=alice&domaine=zone-b", OFFERED));
        assertEquals(Optional.of("zone-a"), opening("", OFFERED), "sans choix, le premier");
        assertEquals(Optional.of("zone-a"), opening("domaine", OFFERED), "un choix vide n'en est pas un");
        assertEquals(Optional.of("zone-a"), opening("domaine=zone-de-bob", OFFERED), "ce qui est à un autre est ignoré");
        assertEquals(Optional.empty(), opening("domaine=zone-b", List.of()));
    }

    @Test
    void theNamesInTheAddressDoNotChange() {
        assertEquals("compte", T9PanelContext.ACCOUNT);
        assertEquals("domaine", T9PanelContext.DOMAIN);
    }

    private static Optional<String> opening(String query, List<String> offered) {
        return new PanelContext(null, null, null, key -> key, () -> "alice", id -> id, null, List.of(), false,
                QueryParameters.fromString(query)).opening(T9PanelContext.DOMAIN, offered);
    }
}
