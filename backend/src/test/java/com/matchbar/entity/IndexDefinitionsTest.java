package com.matchbar.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

/**
 * Índices que Spring Data crea al arrancar (auto-index-creation) para las
 * consultas frecuentes; sin ellos, cada una recorre la colección entera.
 */
class IndexDefinitionsTest {

    private final IndexResolver resolver = IndexResolver.create(mappingContext());

    /** Como el de la aplicación: Instant o BigDecimal se guardan tal cual, no son entidades. */
    private static MongoMappingContext mappingContext() {
        MongoMappingContext context = new MongoMappingContext();
        context.setSimpleTypeHolder(new MongoCustomConversions(List.of()).getSimpleTypeHolder());
        return context;
    }

    @Test
    void cadaDuenioTieneComoMuchoUnBar() {
        assertEquals(true, indexesOf(Bar.class).get("{\"userId\": 1}"));
    }

    @Test
    void losBaresSeFiltranPorEstado() {
        assertEquals(false, indexesOf(Bar.class).get("{\"status\": 1}"));
    }

    @Test
    void laColaDeDireccionesPorBuscarSeLeePorOrdenDeLlegada() {
        assertEquals(false, indexesOf(Bar.class).get("{\"locationStatus\": 1, \"locationRequestedAt\": 1}"));
    }

    @Test
    void lasReseniasDeUnBarSeLeenDeLaMasRecienteALaMasAntigua() {
        assertEquals(false, indexesOf(Review.class).get("{\"barId\": 1, \"createdAt\": -1}"));
    }

    @Test
    void losBaresQueEmitenUnPartidoSeBuscanPorElPartido() {
        assertEquals(false, indexesOf(Broadcast.class).get("{\"matchId\": 1}"));
    }

    @Test
    void losPartidosSeFiltranYOrdenanPorFecha() {
        assertEquals(false, indexesOf(Match.class).get("{\"kickoffAt\": 1}"));
    }

    /**
     * Los índices de la entidad: sus claves en JSON, que conserva el orden (en
     * un índice compuesto decide a qué consultas sirve), y si es único.
     */
    private Map<String, Boolean> indexesOf(Class<?> entity) {
        Map<String, Boolean> indexes = new HashMap<>();
        resolver.resolveIndexFor(entity)
                .forEach(index -> indexes.put(
                        index.getIndexKeys().toJson(),
                        Boolean.TRUE.equals(index.getIndexOptions().get("unique"))));
        return indexes;
    }
}
