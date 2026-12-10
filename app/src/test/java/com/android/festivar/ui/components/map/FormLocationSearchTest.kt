// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FormLocationSearchTest {

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))

  private class FakeLocationRepository(val answer: List<Location>) : LocationRepository {
    val queries = mutableListOf<String>()

    override suspend fun search(query: String): List<Location> {
      queries += query
      return answer
    }
  }

  /** The text the search last reported to the form. */
  private class Field {
    var text = ""
  }

  private fun TestScope.formSearch(field: Field, repository: FakeLocationRepository) =
      FormLocationSearch(this, repository) { field.text = it }

  /** Breaks if a form that passes no repository cannot build its search. */
  @Test
  fun create_withoutARepositoryStartsIdle() = runTest {
    val search = FormLocationSearch(this) {}
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if typing does not reach the form, or the places found are not suggested. */
  @Test
  fun onQueryChange_setsTheFieldAndSuggestsPlaces() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.onQueryChange("Vid")
    advanceUntilIdle()
    assertEquals("Vid", field.text)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if the place a user taps is not chosen, named by the field and closed. */
  @Test
  fun select_choosesThePlaceAndNamesTheFieldAfterIt() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.onQueryChange("Vid")
    advanceUntilIdle()
    search.select(vidy)
    assertEquals(vidy.name, field.text)
    assertEquals(vidy, search.selected.value)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /**
   * Breaks if the form cuts the name of a chosen place at the limit of the field, so that its text
   * no longer names the place it saves.
   */
  @Test
  fun select_ofAPlaceOverTheFieldLimit_keepsTheWholeNameAndThePlace() = runTest {
    val place = Location("a".repeat(LOCATION_FIELD_MAX_LENGTH + 1), vidy.position)
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(emptyList()))
    search.select(place)
    assertEquals(place.name, field.text)
    assertEquals(place, search.locationFor(field.text))
  }

  /** Breaks if editing the text of a chosen place keeps the place. */
  @Test
  fun onQueryChange_forgetsTheChosenPlace() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.select(vidy)
    search.onQueryChange("Parc")
    assertNull(search.selected.value)
  }

  /** Breaks if a space added at an end of the text of a chosen place forgets the place. */
  @Test
  fun onQueryChange_withAnEdgeSpaceKeepsTheChosenPlace() = runTest {
    val field = Field()
    val repository = FakeLocationRepository(listOf(vidy))
    val search = formSearch(field, repository)
    search.select(vidy)
    search.onQueryChange(vidy.name + " ")
    advanceUntilIdle()
    assertEquals(vidy, search.selected.value)
    assertEquals(emptyList<String>(), repository.queries)
  }

  /** Breaks if a text that names no chosen place stays in the form when the focus is lost. */
  @Test
  fun onFocusLost_blanksATextWithoutChosenPlace() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.onQueryChange("Vid")
    search.onFocusLost()
    assertEquals("", field.text)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if losing the focus drops a chosen place. */
  @Test
  fun onFocusLost_keepsTheChosenPlace() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.select(vidy)
    search.onFocusLost()
    assertEquals(vidy.name, field.text)
    assertEquals(vidy, search.selected.value)
  }

  /** Breaks if focusing and leaving an untouched stored text with a place erases or changes it. */
  @Test
  fun onFocusLost_keepsAnUntouchedSeededPlace() = runTest {
    val field = Field().apply { text = vidy.name }
    val repository = FakeLocationRepository(listOf(vidy))
    val search = formSearch(field, repository)
    search.seed(vidy)
    search.onFocusLost()
    advanceUntilIdle()
    assertEquals(vidy, search.selected.value)
    assertEquals(vidy.name, field.text)
    assertEquals(emptyList<String>(), repository.queries)
  }

  /** Breaks if an old form stored with a text and no place loses its text on focus. */
  @Test
  fun onFocusLost_keepsAnUntouchedSeededTextWithoutPlace() = runTest {
    val field = Field().apply { text = "Salle polyvalente" }
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(null)
    search.onFocusLost()
    assertEquals("Salle polyvalente", field.text)
    assertNull(search.selected.value)
    assertNull(search.locationFor("Salle polyvalente"))
  }

  /** Breaks if the text typed over a stored text without choosing a place is not blanked. */
  @Test
  fun onFocusLost_blanksTextTypedOverASeededField() = runTest {
    val field = Field().apply { text = vidy.name }
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    search.onFocusLost()
    assertEquals("", field.text)
    assertNull(search.selected.value)
  }

  /** Breaks if typing the stored text back loses the stored place or blanks the text. */
  @Test
  fun onFocusLost_keepsTheStoredFieldTypedBack() = runTest {
    val field = Field().apply { text = vidy.name }
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    search.onQueryChange(vidy.name)
    assertEquals(vidy, search.locationFor(field.text))
    search.onFocusLost()
    assertEquals(vidy.name, field.text)
    assertEquals(vidy, search.selected.value)
  }

  /** Breaks if the stored name typed back with an edge space is blanked on focus loss. */
  @Test
  fun onFocusLost_keepsTheStoredNameTypedBackWithAnEdgeSpace() = runTest {
    val field = Field().apply { text = vidy.name }
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    search.onQueryChange(vidy.name + " ")
    search.onFocusLost()
    assertEquals(vidy, search.selected.value)
  }

  /** Breaks if a place chosen over a seeded one is not the one the form saves. */
  @Test
  fun location_isTheChosenPlaceOverTheSeededOne() = runTest {
    val epfl = Location("EPFL, Ecublens", GeoPosition(46.5222, 6.5662))
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(epfl)))
    search.seed(vidy)
    search.select(epfl)
    assertEquals(epfl, search.locationFor(field.text))
  }

  /** Breaks if a hand typed field gets the position of the stored place. */
  @Test
  fun location_isNullForATextTypedByHand() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    assertNull(search.locationFor("Parc"))
  }

  /** Breaks if the stored place is lost by spaces added at the ends of the stored text. */
  @Test
  fun location_ignoresSpacesAtTheEndsOfTheStoredText() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    assertEquals(vidy, search.locationFor(vidy.name + " "))
  }

  /** Breaks if seeding again keeps the place chosen for the previous form. */
  @Test
  fun seed_withoutPlaceForgetsThePreviousChosenPlace() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.select(vidy)
    search.seed(null)
    assertNull(search.selected.value)
  }

  /** Breaks if seeding again keeps the typing done before it. */
  @Test
  fun seed_againForgetsThatTheUserTyped() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.onQueryChange("Parc")
    search.seed(null)
    field.text = "Salle polyvalente"
    search.onFocusLost()
    assertEquals("Salle polyvalente", field.text)
  }

  /** Breaks if a place chosen after seeding a stored one does not replace it and name the text. */
  @Test
  fun select_afterSeedReplacesTheStoredPlaceAndTheText() = runTest {
    val epfl = Location("EPFL, Ecublens", GeoPosition(46.5222, 6.5662))
    val field = Field().apply { text = vidy.name }
    val search = formSearch(field, FakeLocationRepository(listOf(epfl)))
    search.seed(vidy)
    search.select(epfl)
    assertEquals(epfl, search.selected.value)
    assertEquals(epfl.name, field.text)
  }

  /** Breaks if seeding a stored place reports the stored text to the form or searches. */
  @Test
  fun seed_withPlaceChoosesItWithoutSettingTheTextOrSearching() = runTest {
    val field = Field().apply { text = "stored" }
    val repository = FakeLocationRepository(listOf(vidy))
    val search = formSearch(field, repository)
    search.seed(vidy)
    advanceUntilIdle()
    assertEquals(vidy, search.selected.value)
    assertEquals("stored", field.text)
    assertEquals(emptyList<String>(), repository.queries)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if a place chosen and then typed with spaces at the ends is not kept on focus loss. */
  @Test
  fun onFocusLost_keepsAChosenPlaceWhoseTextHasSpacesAtTheEnds() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.onQueryChange("Vid")
    advanceUntilIdle()
    search.select(vidy)
    search.onQueryChange(" " + vidy.name + " ")
    search.onFocusLost()
    assertEquals(vidy, search.selected.value)
    assertEquals(" " + vidy.name + " ", field.text)
  }

  /** Breaks if a text typed in a blank form and not chosen survives the focus loss. */
  @Test
  fun onFocusLost_blanksATypedTextOfAFormWithNothingStored() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(null)
    search.onQueryChange("Salle")
    search.onFocusLost()
    assertEquals("", field.text)
    assertNull(search.locationFor(field.text))
  }

  /** Breaks if the place to save is not the chosen one when nothing was seeded. */
  @Test
  fun locationFor_isTheChosenPlaceWithoutSeed() = runTest {
    val field = Field()
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.select(vidy)
    assertEquals(vidy, search.locationFor(field.text))
  }

  /** Breaks if a form with no place chosen and nothing stored gets a place. */
  @Test
  fun locationFor_isNullWhenNothingIsChosenOrStored() = runTest {
    val search = formSearch(Field(), FakeLocationRepository(listOf(vidy)))
    assertNull(search.locationFor(""))
    assertNull(search.locationFor("Parc"))
  }

  /** Breaks if the stored place is dropped once its name is typed back over an edit. */
  @Test
  fun locationFor_isTheStoredPlaceForItsNameTypedBack() = runTest {
    val search = formSearch(Field(), FakeLocationRepository(listOf(vidy)))
    search.seed(vidy)
    search.onQueryChange("Parc")
    assertNull(search.locationFor("Parc"))
    assertEquals(vidy, search.locationFor(vidy.name))
  }

  /**
   * Breaks if a stored text without place, once the user types it again, survives the focus loss
   * although no place was chosen.
   */
  @Test
  fun onFocusLost_blanksTextTypedOverAStoredTextWithoutPlace() = runTest {
    val field = Field().apply { text = "Salle polyvalente" }
    val search = formSearch(field, FakeLocationRepository(listOf(vidy)))
    search.seed(null)
    search.onQueryChange("Salle polyvalente")
    search.onFocusLost()
    assertEquals("", field.text)
  }
}
