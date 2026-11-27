package com.simesa.backend.service;

import com.simesa.backend.dto.PreparationAreaRequest;
import com.simesa.backend.dto.PreparationAreaResponse;
import com.simesa.backend.exception.ApiException;
import com.simesa.backend.model.PreparationArea;
import com.simesa.backend.repository.CategoryRepository;
import com.simesa.backend.repository.PreparationAreaRepository;
import com.simesa.backend.repository.ProductRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para PreparationAreaService (RF-18, CH-M04-01,
 * MODULO4_BACKEND_SPEC.md §9.1 PA-01..PA-12): Mockito puro, sin contexto Spring.
 */
@ExtendWith(MockitoExtension.class)
class PreparationAreaServiceTest {

    @Mock
    private PreparationAreaRepository preparationAreaRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private PreparationAreaService preparationAreaService;

    private PreparationArea cocina;
    private PreparationArea barra;
    private PreparationArea parrillaInactiva;

    @BeforeEach
    void setUp() {
        cocina = new PreparationArea();
        cocina.setId(1);
        cocina.setName("Cocina");
        cocina.setDescription("Cocina general");
        cocina.setIsActive(true);

        barra = new PreparationArea();
        barra.setId(2);
        barra.setName("Barra");
        barra.setDescription("Barra de bebidas");
        barra.setIsActive(true);

        parrillaInactiva = new PreparationArea();
        parrillaInactiva.setId(3);
        parrillaInactiva.setName("Parrilla");
        parrillaInactiva.setDescription(null);
        parrillaInactiva.setIsActive(false);
    }

    @Test
    @DisplayName("PA-01: listar areas orden por name ASC con categoriesCount (incluye inactivas)")
    void testListAreas() {
        // findAllByOrderByNameAsc garantiza el orden por nombre; el conteo incluye categorías
        // inactivas (countByDestinationArea no filtra por isActive, patrón tablesCount, §4.2.1).
        when(preparationAreaRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of(barra, cocina, parrillaInactiva));
        when(categoryRepository.countByDestinationArea("Barra")).thenReturn(0L);
        when(categoryRepository.countByDestinationArea("Cocina")).thenReturn(2L);
        when(categoryRepository.countByDestinationArea("Parrilla")).thenReturn(1L);

        List<PreparationAreaResponse> areas = preparationAreaService.listAreas();

        assertEquals(3, areas.size());
        assertEquals("Barra", areas.get(0).name());
        assertEquals("Cocina", areas.get(1).name());
        assertEquals("Parrilla", areas.get(2).name());
        assertEquals(0, areas.get(0).categoriesCount());
        assertEquals(2, areas.get(1).categoriesCount());
        assertEquals(1, areas.get(2).categoriesCount());
        assertEquals(Boolean.FALSE, areas.get(2).isActive());
    }

    @Test
    @DisplayName("PA-02: crear area valida responde con isActive por defecto y description nullable")
    void testCreateAreaValid() {
        when(preparationAreaRepository.existsByName("Ensaladas")).thenReturn(false);
        when(preparationAreaRepository.saveAndFlush(any(PreparationArea.class))).thenAnswer(inv -> {
            PreparationArea saved = inv.getArgument(0);
            saved.setId(9);
            return saved;
        });
        when(categoryRepository.countByDestinationArea("Ensaladas")).thenReturn(0L);

        PreparationAreaResponse response = preparationAreaService.createArea(
                new PreparationAreaRequest("Ensaladas", null, null));

        assertEquals("Ensaladas", response.name());
        assertNull(response.description(), "description es nullable");
        assertEquals(Boolean.TRUE, response.isActive(), "isActive default true");
        assertEquals(0, response.categoriesCount());
        verify(preparationAreaRepository).saveAndFlush(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-03: crear con nombre duplicado responde 409")
    void testCreateAreaDuplicateName() {
        when(preparationAreaRepository.existsByName("Cocina")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.createArea(
                new PreparationAreaRequest("Cocina", "Otra descripción", null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Ya existe un área de preparación con ese nombre", ex.getMessage());
        verify(preparationAreaRepository, never()).saveAndFlush(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-04: crear con nombre duplicado inactivo tambien responde 409 (unicidad total)")
    void testCreateAreaDuplicateInactiveName() {
        // existsByName no filtra por isActive: la unicidad cubre todas las filas (§4.2.2)
        when(preparationAreaRepository.existsByName("Parrilla")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.createArea(
                new PreparationAreaRequest("Parrilla", null, true)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Ya existe un área de preparación con ese nombre", ex.getMessage());
        verify(preparationAreaRepository, never()).saveAndFlush(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-05: el 400 de nombre en blanco lo declara Bean Validation (contrato del DTO)")
    void testCreateAreaBlankNameDeclaredByBeanValidation() {
        // Sin MockMvc ni contexto Spring (§9.1 patrón obligatorio): se verifica que el DTO
        // declara las restricciones exactas que el @Valid del controlador convierte en 400.
        try {
            Field name = PreparationAreaRequest.class.getDeclaredField("name");
            NotBlank notBlank = name.getAnnotation(NotBlank.class);
            assertNotNull(notBlank, "name debe declarar @NotBlank (400 «El nombre del área es obligatorio»)");
            assertEquals("El nombre del área es obligatorio", notBlank.message());
            Size nameSize = name.getAnnotation(Size.class);
            assertNotNull(nameSize);
            assertEquals(100, nameSize.max());
            assertEquals("El nombre no puede exceder 100 caracteres", nameSize.message());

            Field description = PreparationAreaRequest.class.getDeclaredField("description");
            Size descriptionSize = description.getAnnotation(Size.class);
            assertNotNull(descriptionSize);
            assertEquals(255, descriptionSize.max());
            assertEquals("La descripción no puede exceder 255 caracteres", descriptionSize.message());
        } catch (NoSuchFieldException e) {
            fail("Campo inesperado en PreparationAreaRequest: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("PA-06: PUT de description/isActive sobre area referenciada responde 200 (siempre editables)")
    void testUpdateReferencedAreaDescriptionAndActiveFlag() {
        // area referenciada por una categoría, pero el nombre no cambia ⇒ editable (§4.2.3 regla 3)
        when(preparationAreaRepository.findById(1)).thenReturn(Optional.of(cocina));
        when(preparationAreaRepository.save(any(PreparationArea.class))).thenAnswer(inv -> inv.getArgument(0));
        when(categoryRepository.countByDestinationArea("Cocina")).thenReturn(3L);

        PreparationAreaResponse response = preparationAreaService.updateArea(1,
                new PreparationAreaRequest("Cocina", "Cocina renovada", false));

        assertEquals("Cocina", response.name());
        assertEquals("Cocina renovada", response.description());
        assertEquals(Boolean.FALSE, response.isActive());
        assertEquals(3, response.categoriesCount());
        // el nombre no cambió: no se consultan las referencias
        verify(categoryRepository, never()).existsByDestinationArea(any());
        verify(productRepository, never()).existsByDestinationArea(any());
    }

    @Test
    @DisplayName("PA-07: PUT renombrar area referenciada por una categoria responde 409")
    void testUpdateRenameReferencedByCategory() {
        when(preparationAreaRepository.findById(1)).thenReturn(Optional.of(cocina));
        when(categoryRepository.existsByDestinationArea("Cocina")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.updateArea(1,
                new PreparationAreaRequest("Cocina Central", null, null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("No se puede renombrar el área: tiene categorías o productos asociados", ex.getMessage());
        verify(preparationAreaRepository, never()).save(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-08: PUT renombrar area referenciada por un producto responde 409 con el mismo literal")
    void testUpdateRenameReferencedByProduct() {
        when(preparationAreaRepository.findById(1)).thenReturn(Optional.of(cocina));
        when(categoryRepository.existsByDestinationArea("Cocina")).thenReturn(false);
        when(productRepository.existsByDestinationArea("Cocina")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.updateArea(1,
                new PreparationAreaRequest("Cocina Central", null, null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("No se puede renombrar el área: tiene categorías o productos asociados", ex.getMessage());
        verify(preparationAreaRepository, never()).save(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-09: PUT renombrar area sin referencias responde 200")
    void testUpdateRenameWithoutReferences() {
        when(preparationAreaRepository.findById(3)).thenReturn(Optional.of(parrillaInactiva));
        when(categoryRepository.existsByDestinationArea("Parrilla")).thenReturn(false);
        when(productRepository.existsByDestinationArea("Parrilla")).thenReturn(false);
        when(preparationAreaRepository.existsByName("Parrilla Americana")).thenReturn(false);
        when(preparationAreaRepository.save(any(PreparationArea.class))).thenAnswer(inv -> inv.getArgument(0));
        when(categoryRepository.countByDestinationArea("Parrilla Americana")).thenReturn(0L);

        PreparationAreaResponse response = preparationAreaService.updateArea(3,
                new PreparationAreaRequest("Parrilla Americana", "Parrilla", true));

        assertEquals("Parrilla Americana", response.name());
        assertEquals(Boolean.TRUE, response.isActive());
        verify(preparationAreaRepository).save(parrillaInactiva);
    }

    @Test
    @DisplayName("PA-09b: PUT renombrar hacia un nombre ya usado por otra area responde 409 duplicado")
    void testUpdateRenameToExistingName() {
        when(preparationAreaRepository.findById(3)).thenReturn(Optional.of(parrillaInactiva));
        when(categoryRepository.existsByDestinationArea("Parrilla")).thenReturn(false);
        when(productRepository.existsByDestinationArea("Parrilla")).thenReturn(false);
        when(preparationAreaRepository.existsByName("Barra")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.updateArea(3,
                new PreparationAreaRequest("Barra", null, null)));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Ya existe un área de preparación con ese nombre", ex.getMessage());
        verify(preparationAreaRepository, never()).save(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-10: PUT de area inexistente responde 404")
    void testUpdateAreaNotFound() {
        when(preparationAreaRepository.findById(99)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.updateArea(99,
                new PreparationAreaRequest("Cualquiera", null, null)));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertEquals("Área de preparación no encontrada", ex.getMessage());
    }

    @Test
    @DisplayName("PA-11: DELETE de area referenciada responde 409 sin borrar")
    void testDeleteReferencedArea() {
        when(preparationAreaRepository.findById(1)).thenReturn(Optional.of(cocina));
        when(categoryRepository.existsByDestinationArea("Cocina")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> preparationAreaService.deleteArea(1));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("No se puede eliminar el área: tiene categorías o productos asociados", ex.getMessage());
        verify(preparationAreaRepository, never()).delete(any(PreparationArea.class));
    }

    @Test
    @DisplayName("PA-12: DELETE de area sin referencias hace borrado fisico")
    void testDeleteUnreferencedArea() {
        when(preparationAreaRepository.findById(3)).thenReturn(Optional.of(parrillaInactiva));
        when(categoryRepository.existsByDestinationArea("Parrilla")).thenReturn(false);
        when(productRepository.existsByDestinationArea("Parrilla")).thenReturn(false);

        preparationAreaService.deleteArea(3);

        // borrado físico (§11.13): la fila desaparece; el nombre puede recrearse después
        verify(preparationAreaRepository).delete(parrillaInactiva);
    }
}
