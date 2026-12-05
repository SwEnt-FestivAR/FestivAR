// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import com.android.festivar.model.map.Location
import com.android.festivar.model.map.LocationRepository
import com.android.festivar.model.map.geometry.GeoPosition
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationSearchTest {

  private val vidy = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012))
  private val epfl = Location("EPFL, Ecublens", GeoPosition(46.5222, 6.5662))

  /** A fake that records the queries and answers with [answer]. */
  private class FakeLocationRepository(var answer: suspend (String) -> List<Location>) :
      LocationRepository {
    val queries = mutableListOf<String>()

    override suspend fun search(query: String): List<Location> {
      queries += query
      return answer(query)
    }
  }

  private fun TestScope.search(repository: FakeLocationRepository) =
      LocationSearch(this, repository, debounceMillis = 300)

  /** Breaks if a search state other than Idle is shown before the user types anything. */
  @Test
  fun startsIdle() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    assertEquals(LocationSearchState.Idle, search.state.value)
    assertNull(search.selected.value)
  }

  /** Breaks if the state is not Searching from the first key until the answer arrives. */
  @Test
  fun typing_showsSearchingUntilTheAnswerArrives() = runTest {
    val answer = CompletableDeferred<List<Location>>()
    val search = search(FakeLocationRepository { answer.await() })
    search.onQueryChange("vid")
    assertEquals(LocationSearchState.Searching, search.state.value)
    advanceTimeBy(301.milliseconds)
    assertEquals(LocationSearchState.Searching, search.state.value)
    answer.complete(listOf(vidy))
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if the places found are not shown in the order the repository returned them. */
  @Test
  fun results_keepTheRepositoryOrder() = runTest {
    val search = search(FakeLocationRepository { listOf(epfl, vidy) })
    search.onQueryChange("lausanne")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(epfl, vidy)), search.state.value)
  }

  /** Breaks if an empty answer is shown as an empty results list instead of NoResult. */
  @Test
  fun emptyAnswer_isNoResult() = runTest {
    val search = search(FakeLocationRepository { emptyList() })
    search.onQueryChange("zzzz")
    advanceUntilIdle()
    assertEquals(LocationSearchState.NoResult, search.state.value)
  }

  /** Breaks if Results can hold no place, so that a screen could show a blank list. */
  @Test
  fun results_refuseAnEmptyList() {
    assertThrows(IllegalArgumentException::class.java) { LocationSearchState.Results(emptyList()) }
  }

  /** Breaks if an unreachable service is not reported as the Error state. */
  @Test
  fun ioException_isError() = runTest {
    val search = search(FakeLocationRepository { throw IOException("offline") })
    search.onQueryChange("vidy")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Error, search.state.value)
  }

  /** Breaks if a search after an error stays stuck on Error. */
  @Test
  fun newQuery_recoversFromError() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    repository.answer = { listOf(vidy) }
    search.onQueryChange("vidy2")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /**
   * Breaks if a key typed before the pause ends does not restart the wait, so that a request is
   * sent for a text the user was still typing.
   */
  @Test
  fun typingFast_sendsOnlyTheLastQuery() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("v")
    advanceTimeBy(200.milliseconds)
    search.onQueryChange("vi")
    advanceTimeBy(200.milliseconds)
    search.onQueryChange("vid")
    advanceUntilIdle()
    assertEquals(listOf("vid"), repository.queries)
  }

  /** Breaks if the answer of an older, slower query overwrites the one of the newer query. */
  @Test
  fun newerQuery_cancelsTheOlderOne() = runTest {
    val slow = CompletableDeferred<List<Location>>()
    val repository = FakeLocationRepository { query ->
      if (query == "old") slow.await() else listOf(epfl)
    }
    val search = search(repository)
    search.onQueryChange("old")
    advanceTimeBy(301.milliseconds)
    search.onQueryChange("new")
    advanceUntilIdle()
    slow.complete(listOf(vidy))
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(epfl)), search.state.value)
  }

  /** Breaks if a blank query still sends a request or leaves a list on screen. */
  @Test
  fun blankQuery_showsNothingAndCancelsTheSearch() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vidy")
    search.onQueryChange("   ")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Idle, search.state.value)
    assertEquals(emptyList<String>(), repository.queries)
  }

  /** Breaks if clearing the field after results does not hide the results. */
  @Test
  fun clearingTheField_hidesTheResults() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vidy")
    advanceUntilIdle()
    search.onQueryChange("")
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if the chosen place does not reach the form with its name and position. */
  @Test
  fun select_givesTheNameAndPositionAndClosesTheList() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy, epfl) })
    search.onQueryChange("lausanne")
    advanceUntilIdle()
    search.select(epfl)
    assertEquals(epfl, search.selected.value)
    assertEquals("EPFL, Ecublens", search.selected.value?.name)
    assertEquals(GeoPosition(46.5222, 6.5662), search.selected.value?.position)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if a search still running when a place is chosen reopens the list afterwards. */
  @Test
  fun select_cancelsTheSearchInProgress() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vid")
    search.select(vidy)
    advanceUntilIdle()
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if editing the text after a choice keeps a place the text no longer names. */
  @Test
  fun editingTheQuery_forgetsTheSelection() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.select(vidy)
    search.onQueryChange("vidy 2")
    assertNull(search.selected.value)
  }

  /** Breaks if the field text is not the last text typed. */
  @Test
  fun query_isTheLastTextTyped() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    assertEquals("", search.query.value)
    search.onQueryChange("vid")
    assertEquals("vid", search.query.value)
  }

  /** Breaks if choosing a place does not fill the field with the name of the place. */
  @Test
  fun select_fillsTheQueryWithTheName() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.select(vidy)
    assertEquals("Parc de Vidy, Lausanne", search.query.value)
  }

  /** Breaks if the same text reported twice clears the chosen place. */
  @Test
  fun sameQueryTwice_keepsTheSelection() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.select(vidy)
    search.onQueryChange("Parc de Vidy, Lausanne")
    advanceUntilIdle()
    assertEquals(vidy, search.selected.value)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if the same text reported twice restarts the search and sends a second request. */
  @Test
  fun sameQueryTwice_doesNotSearchAgain() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.onQueryChange("vid")
    advanceUntilIdle()
    assertEquals(listOf("vid"), repository.queries)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if a space added after a chosen place clears the choice. */
  @Test
  fun trailingSpaceAfterAChoice_keepsTheSelection() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.select(vidy)
    search.onQueryChange("Parc de Vidy, Lausanne ")
    advanceUntilIdle()
    assertEquals(vidy, search.selected.value)
    assertEquals(LocationSearchState.Idle, search.state.value)
  }

  /** Breaks if a space added after a search sends a second, identical request. */
  @Test
  fun trailingSpace_doesNotSearchAgain() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.onQueryChange("vid ")
    advanceUntilIdle()
    assertEquals(listOf("vid"), repository.queries)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if a space added after a failed search does not let the user retry. */
  @Test
  fun trailingSpaceAfterAnError_searchesAgain() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    assertEquals(LocationSearchState.Error, search.state.value)
    repository.answer = { listOf(vidy) }
    search.onQueryChange("vidy ")
    advanceUntilIdle()
    assertEquals(listOf("vidy", "vidy "), repository.queries)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if every space added during the pause of a retry restarts the wait. */
  @Test
  fun trailingSpacesDuringARetry_doNotRestartTheWait() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    repository.answer = { listOf(vidy) }
    search.onQueryChange("vidy ")
    advanceTimeBy(200.milliseconds)
    search.onQueryChange("vidy  ")
    advanceTimeBy(101.milliseconds)
    assertEquals(listOf("vidy", "vidy "), repository.queries)
  }

  /** Breaks if the Try again button does not search again for the text of the field. */
  @Test
  fun retry_afterAnError_searchesAgainForTheSameText() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    repository.answer = { listOf(vidy) }
    search.retry()
    assertEquals(LocationSearchState.Searching, search.state.value)
    advanceUntilIdle()
    assertEquals(listOf("vidy", "vidy"), repository.queries)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
    assertEquals("vidy", search.query.value)
  }

  /** Breaks if Try again waits for the pause that is meant for typing. */
  @Test
  fun retry_doesNotWaitForTheTypingPause() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    repository.answer = { listOf(vidy) }
    search.retry()
    runCurrent()
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if a retry that fails again does not end in the Error state. */
  @Test
  fun retry_thatFailsAgain_isAnErrorAgain() = runTest {
    val search = search(FakeLocationRepository { throw IOException("offline") })
    search.onQueryChange("vidy")
    advanceUntilIdle()
    search.retry()
    advanceUntilIdle()
    assertEquals(LocationSearchState.Error, search.state.value)
  }

  /** Breaks if a second tap on Try again, while the new search runs, sends a second request. */
  @Test
  fun retry_tappedTwice_sendsOneRequest() = runTest {
    val repository = FakeLocationRepository { throw IOException("offline") }
    val search = search(repository)
    search.onQueryChange("vidy")
    advanceUntilIdle()
    repository.answer = { listOf(vidy) }
    search.retry()
    search.retry()
    advanceUntilIdle()
    assertEquals(listOf("vidy", "vidy"), repository.queries)
  }

  /** Breaks if retry searches again when the last search did not fail. */
  @Test
  fun retry_withoutAnError_doesNothing() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.retry()
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.retry()
    advanceUntilIdle()
    assertEquals(listOf("vid"), repository.queries)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if a space added before the text sends a second, identical request. */
  @Test
  fun leadingSpace_doesNotSearchAgain() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vid")
    advanceUntilIdle()
    search.onQueryChange(" vid")
    advanceUntilIdle()
    assertEquals(listOf("vid"), repository.queries)
    assertEquals(" vid", search.query.value)
    assertEquals(LocationSearchState.Results(listOf(vidy)), search.state.value)
  }

  /** Breaks if a search stopped by a newer query is reported as a failed search. */
  @Test
  fun cancelledSearch_isNotAnError() = runTest {
    val never = CompletableDeferred<List<Location>>()
    val repository = FakeLocationRepository { query ->
      if (query == "old") never.await() else listOf(epfl)
    }
    val search = search(repository)
    search.onQueryChange("old")
    advanceTimeBy(301.milliseconds)
    search.onQueryChange("new")
    // Lets the cancelled search run its catch clauses, before the new one starts.
    runCurrent()
    assertEquals(LocationSearchState.Searching, search.state.value)
    advanceUntilIdle()
    assertEquals(LocationSearchState.Results(listOf(epfl)), search.state.value)
  }

  /** Breaks if a space added during the pause restarts the wait before the search. */
  @Test
  fun trailingSpaceDuringThePause_doesNotRestartTheWait() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vid")
    advanceTimeBy(200.milliseconds)
    search.onQueryChange("vid ")
    advanceTimeBy(101.milliseconds)
    assertEquals(listOf("vid"), repository.queries)
  }

  /** Breaks if the text of the field does not follow a change of spaces only. */
  @Test
  fun trailingSpace_updatesTheQuery() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vid")
    search.onQueryChange("vid ")
    assertEquals("vid ", search.query.value)
    search.onQueryChange("vid")
    assertEquals("vid", search.query.value)
  }

  /** Breaks if erasing the text down to spaces leaves the results of the old text on screen. */
  @Test
  fun erasingTheTextDownToSpaces_hidesTheResults() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("a  ")
    advanceUntilIdle()
    search.onQueryChange("  ")
    assertEquals(LocationSearchState.Idle, search.state.value)
    assertEquals("  ", search.query.value)
  }

  /** Breaks if the same text reported during the pause restarts the wait before the search. */
  @Test
  fun sameQueryDuringThePause_doesNotRestartTheWait() = runTest {
    val repository = FakeLocationRepository { listOf(vidy) }
    val search = search(repository)
    search.onQueryChange("vid")
    advanceTimeBy(200.milliseconds)
    search.onQueryChange("vid")
    advanceTimeBy(101.milliseconds)
    assertEquals(listOf("vid"), repository.queries)
  }

  /** Breaks if a text that names no chosen place is kept when the field loses the focus. */
  @Test
  fun focusLost_afterTyping_blanksTheFieldAndClosesTheList() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.onQueryChange("vid")
    advanceUntilIdle()

    search.onFocusLost()

    assertEquals("", search.query.value)
    assertEquals(LocationSearchState.Idle, search.state.value)
    assertNull(search.selected.value)
  }

  /** Breaks if the chosen place is lost when the field loses the focus. */
  @Test
  fun focusLost_afterChoosingAPlace_keepsThePlace() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.select(vidy)

    search.onFocusLost()

    assertEquals(vidy.name, search.query.value)
    assertEquals(vidy, search.selected.value)
  }

  /** Breaks if the edited name of a chosen place is kept when the field loses the focus. */
  @Test
  fun focusLost_afterEditingAChosenPlace_blanksTheField() = runTest {
    val search = search(FakeLocationRepository { listOf(vidy) })
    search.select(vidy)
    search.onQueryChange("Parc")

    search.onFocusLost()

    assertEquals("", search.query.value)
    assertNull(search.selected.value)
  }

  /** Breaks if the answer of a search still running shows after the field lost the focus. */
  @Test
  fun focusLost_whileSearching_dropsTheAnswer() = runTest {
    val answer = CompletableDeferred<List<Location>>()
    val search = search(FakeLocationRepository { answer.await() })
    search.onQueryChange("vid")
    advanceTimeBy(301.milliseconds)

    search.onFocusLost()
    answer.complete(listOf(vidy))
    advanceUntilIdle()

    assertEquals(LocationSearchState.Idle, search.state.value)
    assertEquals("", search.query.value)
  }
}
