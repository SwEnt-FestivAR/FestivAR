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

  /** Breaks if a key typed before the pause ends does not restart the wait or sends a request. */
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
}
