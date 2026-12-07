package roofsense.adapters.ui;

import io.avaje.inject.BeanScope;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.Start;
import org.testfx.service.query.EmptyNodeQueryException;
import roofsense.entities.Coordinates;
import roofsense.entities.Roof;
import roofsense.usecases.RoofsManager;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.testfx.util.WaitForAsyncUtils.waitFor;
import static org.testfx.util.WaitForAsyncUtils.waitForFxEvents;

// CHECKSTYLE: MultipleStringLiterals OFF
// CHECKSTYLE: MagicNumber OFF

/**
 * Test class for {@link RoofsRegistryNode}.
 */
class RoofsRegistryNodeTest extends AbstractNodeTest {

    private static final String ROOFS_TABLE_NQ = "#roofsTableView";
    private static final String SEARCH_ROOFS_TEXT_FIELD_NQ = "#searchRoofsTextField";
    private static final String ADD_NEW_ROOF_BUTTON_NQ = "#addRoofButton";
    private static final String EDIT_ROOF_BUTTON_NQ = "#editRoofButton";
    private static final String REMOVE_ROOF_BUTTON_NQ = "#removeRoofButton";

    private static final String ROOF_FORM_ROOT_NODE_NQ = "#roofFormNode";
    private static final String ROOF_FORM_SAVE_BUTTON_NQ = "#saveButton";
    private static final String ROOF_FORM_CODE_TEXT_FIELD_NQ = "#codeTextField";
    private static final String ROOF_FORM_BUILDING_ADDRESS_TEXT_FIELD_NQ = "#buildingAddressTextField";
    private static final String ROOF_FORM_LATITUDE_TEXT_FIELD_NQ = "#latitudeTextField";
    private static final String ROOF_FORM_LONGITUDE_TEXT_FIELD_NQ = "#longitudeTextField";

    private List<Roof> roofs;
    private RoofsManager manager;
    private Stage stage;
    private WebEngineAdapter mockWebEngine;
    private SimpleBooleanProperty mapLoaded;

    @Start
    void start(final Stage testfxStage) {
        stage = testfxStage;
        testfxStage.setScene(buildScene());
        testfxStage.show();
    }

    private Scene buildScene() {
        final var injector = BeanScope.builder().build();

        manager = injector.get(RoofsManager.class);

        roofs = List.of(
                new Roof("code1", "address1", new Coordinates(44.14, 12.34)),
                new Roof("code2", "address2", new Coordinates(44.15, 12.35)),
                new Roof("code3", "address3", new Coordinates(44.16, 12.36)),
                new Roof("code4", "address4", new Coordinates(44.17, 12.37)),
                new Roof("code5", "address5", new Coordinates(44.18, 12.38))
        );
        roofs.forEach(manager::save);

        final var node = injector.get(RoofsRegistryNode.class);

        final var scene = new Scene(node);
        scene.getStylesheets().add(Stages.STYLESHEET_URL_STRING);
        return scene;
    }

    private Scene buildSceneWithMockMap() {
        final var injector = BeanScope.builder().build();

        manager = injector.get(RoofsManager.class);

        roofs = List.of(
                new Roof("code1", "address1", new Coordinates(44.14, 12.34)),
                new Roof("code2", "address2", new Coordinates(44.15, 12.35)),
                new Roof("code3", "address3", new Coordinates(44.16, 12.36)),
                new Roof("code4", "address4", new Coordinates(44.17, 12.37)),
                new Roof("code5", "address5", new Coordinates(44.18, 12.38))
        );
        roofs.forEach(manager::save);

        mockWebEngine = mock(WebEngineAdapter.class);
        mapLoaded = new SimpleBooleanProperty(false);
        when(mockWebEngine.loadedProperty()).thenReturn(mapLoaded);
        when(mockWebEngine.executeScript(anyString())).thenReturn(UUID.randomUUID().toString());

        final var node = new RoofsRegistryNode(manager, new LeafletMap(mockWebEngine));

        final var scene = new Scene(node);
        scene.getStylesheets().add(Stages.STYLESHEET_URL_STRING);
        return scene;
    }

    private void showMockMapScene(final FxRobot robot) {
        robot.interact(() -> stage.setScene(buildSceneWithMockMap()));
        waitForFxEvents();
        robot.interact(() -> mapLoaded.set(true));
        waitForFxEvents();
    }

    private void searchFor(final FxRobot robot, final String searchTerm) {
        final TextField searchField = robot.lookup(SEARCH_ROOFS_TEXT_FIELD_NQ).queryAs(TextField.class);
        robot.interact(() -> searchField.setText(searchTerm));
        waitForFxEvents();
    }

    private void assertMapShowsExactly(final List<Roof> expectedRoofs) {
        final var scriptCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockWebEngine, atLeastOnce()).executeScript(scriptCaptor.capture());
        final var scripts = scriptCaptor.getAllValues();
        final var lastClearIndex = scripts.lastIndexOf("removeAllMarkers()");
        assertTrue(lastClearIndex >= 0, "expected the map markers to be cleared before adding the search results");
        final var markerScripts = scripts
                .subList(lastClearIndex + 1, scripts.size())
                .stream()
                .filter(script -> script.startsWith("addMarker("))
                .toList();
        assertEquals(expectedRoofs.size(), markerScripts.size());
        for (final var roof : expectedRoofs) {
            assertTrue(
                    markerScripts.stream().anyMatch(script -> script.contains(roof.getCode())),
                    () -> "expected a marker for roof " + roof.getCode()
            );
        }
    }

    @Override
    protected Stage getStage() {
        final var stage = new Stage();
        stage.setScene(buildScene());
        stage.show();
        return stage;
    }

    @Test
    void nodeInitialStatusTest(final FxRobot robot) {
        final var roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();

        assertIterableEquals(roofs, roofsTableView.getItems());

        assertFalse(robot.lookup(ADD_NEW_ROOF_BUTTON_NQ).queryButton().isDisabled());
        assertTrue(robot.lookup(REMOVE_ROOF_BUTTON_NQ).queryButton().isDisabled());
    }

    @Test
    void searchingRoofWithSearchTermMatchingOneRoofCodeTest(final FxRobot robot) {
        // given
        final var roof = roofs.getFirst();
        final var searchTerm = roof.getCode();

        // when
        robot.clickOn(SEARCH_ROOFS_TEXT_FIELD_NQ).write(searchTerm);
        waitForFxEvents();

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(1, roofsTableView.getItems().size());
        assertEquals(roof, roofsTableView.getItems().getFirst());
    }

    @Test
    void searchingRoofsWithSearchTermMatchingAllRoofsCodeTest(final FxRobot robot) {
        // given
        final var searchTerm = "code";
        final var matchingRoofs = roofs.stream().filter(r -> r.getCode().contains(searchTerm)).toList();

        // when
        robot.clickOn(SEARCH_ROOFS_TEXT_FIELD_NQ).write(searchTerm);
        waitForFxEvents();

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertIterableEquals(matchingRoofs, roofsTableView.getItems());
    }

    @Test
    void searchingRoofsWithSearchTermMatchingNoneTest(final FxRobot robot) {
        // given
        final var searchTerm = "a_random_string";

        // when
        robot.clickOn(SEARCH_ROOFS_TEXT_FIELD_NQ).write(searchTerm);

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(0, roofsTableView.getItems().size());
    }

    @Test
    void initialLoadShouldAddAllRoofsToMapTest(final FxRobot robot) {
        // when - the map finishes loading after the node is shown
        robot.interact(() -> stage.setScene(buildSceneWithMockMap()));
        waitForFxEvents();
        robot.interact(() -> mapLoaded.set(true));
        waitForFxEvents();

        // then - every roof is displayed both in the table and on the map
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertIterableEquals(roofs, roofsTableView.getItems());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void searchingSingleRoofShouldAddItsMarkerToMapTest(final FxRobot robot) {
        // given
        showMockMapScene(robot);
        final var expectedRoof = roofs.getFirst();

        // when
        searchFor(robot, expectedRoof.getCode());

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(1, roofsTableView.getItems().size());
        assertEquals(expectedRoof, roofsTableView.getItems().getFirst());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void searchingAllRoofsShouldAddOneMarkerPerRoofToMapTest(final FxRobot robot) {
        // given
        showMockMapScene(robot);

        // when
        searchFor(robot, "code");

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertIterableEquals(roofs, roofsTableView.getItems());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void searchingWithNoMatchShouldClearMapMarkersTest(final FxRobot robot) {
        // given
        showMockMapScene(robot);

        // when
        searchFor(robot, "a_random_string");

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(0, roofsTableView.getItems().size());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void searchingByAddressShouldAddMatchingMarkerToMapTest(final FxRobot robot) {
        // given
        showMockMapScene(robot);
        final var expectedRoof = roofs.get(2);

        // when
        searchFor(robot, expectedRoof.getBuildingAddress());

        // then
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(1, roofsTableView.getItems().size());
        assertEquals(expectedRoof, roofsTableView.getItems().getFirst());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void searchingTwiceShouldReplaceMapMarkersTest(final FxRobot robot) {
        // given
        showMockMapScene(robot);
        searchFor(robot, roofs.getFirst().getCode());
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();
        assertEquals(1, roofsTableView.getItems().size());
        assertMapShowsExactly(roofsTableView.getItems());

        // when - a new search matching a different roof is performed
        final var expectedRoof = roofs.get(1);
        searchFor(robot, expectedRoof.getCode());

        // then - only the new search result is displayed in the table and on the map
        assertEquals(1, roofsTableView.getItems().size());
        assertEquals(expectedRoof, roofsTableView.getItems().getFirst());
        assertMapShowsExactly(roofsTableView.getItems());
    }

    @Test
    void addRoofSuccessfulJourneyTest(final FxRobot robot) throws TimeoutException {
        // given
        final var searchTerm = "code1";
        final var newRoofCode = "code12";
        final var newRoofBuildingAddress = "address 12";
        final var newRoofCoords = new Coordinates(44.20, 12.40);
        final var newRoof = new Roof(newRoofCode, newRoofBuildingAddress, newRoofCoords);
        final var roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();

        // when
        robot.clickOn(SEARCH_ROOFS_TEXT_FIELD_NQ).write(searchTerm);
        robot.clickOn(ADD_NEW_ROOF_BUTTON_NQ);
        waitForFxEvents();
        robot.clickOn(ROOF_FORM_CODE_TEXT_FIELD_NQ).write(newRoofCode);
        robot.clickOn(ROOF_FORM_BUILDING_ADDRESS_TEXT_FIELD_NQ).write(newRoofBuildingAddress);
        robot.clickOn(ROOF_FORM_LATITUDE_TEXT_FIELD_NQ).write("44.2");
        robot.clickOn(ROOF_FORM_LONGITUDE_TEXT_FIELD_NQ).write("12.4");
        robot.clickOn(ROOF_FORM_SAVE_BUTTON_NQ);
        waitForFxEvents();
        // wait for the roof form to be closed
        waitFor(
                5, TimeUnit.SECONDS, () -> {
                    try {
                        robot.lookup(ROOF_FORM_ROOT_NODE_NQ).queryParent();
                        return false;
                    } catch (final EmptyNodeQueryException e) {
                        return true;
                    }
                }
        );

        // then - the new roof should be visible in the table and persisted in the database
        assertTrue(roofsTableView.getItems().contains(newRoof));
        assertIterableEquals(manager.search(searchTerm), roofsTableView.getItems());
    }

    @Test
    void editRoofSuccessfulJourneyTest(final FxRobot robot) throws TimeoutException {
        // given
        final var searchTerm = "code1";
        final var textToAdd = " - edited";
        final var roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();

        // when
        robot.clickOn(SEARCH_ROOFS_TEXT_FIELD_NQ).write(searchTerm);
        final var roofToEdit = (Roof) roofsTableView.getItems().getFirst();
        roofsTableView.getSelectionModel().select(roofToEdit);
        robot.clickOn(EDIT_ROOF_BUTTON_NQ);
        waitForFxEvents();
        robot.clickOn(ROOF_FORM_BUILDING_ADDRESS_TEXT_FIELD_NQ).write(textToAdd);
        robot.clickOn(ROOF_FORM_SAVE_BUTTON_NQ);
        waitForFxEvents();
        // wait for the roof form to be closed
        waitFor(
                5, TimeUnit.SECONDS, () -> {
                    try {
                        robot.lookup(ROOF_FORM_ROOT_NODE_NQ).queryParent();
                        return false;
                    } catch (final EmptyNodeQueryException e) {
                        return true;
                    }
                }
        );

        // then - the roofs table should have been updated and the updated roof persisted in the database
        final var updatedRoof = robot
                .lookup(ROOFS_TABLE_NQ)
                .<Roof>queryTableView()
                .getItems()
                .stream()
                .filter(r -> r.getCode().equals(roofToEdit.getCode()))
                .findFirst()
                .orElse(null);
        assertNotNull(updatedRoof);
        assertEquals(roofToEdit.getBuildingAddress() + textToAdd, updatedRoof.getBuildingAddress());
        assertTrue(manager.exists(updatedRoof));

        assertTrue(robot.lookup(EDIT_ROOF_BUTTON_NQ).queryButton().isDisabled());
    }

    @Test
    void removeRoofSuccessfulJourneyTest(final FxRobot robot) {
        // given
        final TableView<Roof> roofsTableView = robot.lookup(ROOFS_TABLE_NQ).queryTableView();

        // when
        roofsTableView.getSelectionModel().select(0);
        final var roofToRemove = roofsTableView.getSelectionModel().getSelectedItem();
        robot.clickOn(REMOVE_ROOF_BUTTON_NQ);
        waitForFxEvents();

        // then
        assertFalse(manager.exists(roofToRemove));
        assertFalse(roofsTableView.getItems().contains(roofToRemove));
        assertTrue(robot.lookup(REMOVE_ROOF_BUTTON_NQ).queryButton().isDisabled());
    }

}
