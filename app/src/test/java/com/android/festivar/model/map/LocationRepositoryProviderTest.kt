// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map

import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRepositoryProviderTest {
  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = LocationRepositoryProvider.reset()

  /** Breaks if the provider builds a new repository per read, which breaks the rate limit. */
  @Test
  fun repository_isTheSameInstanceForAllUsers() {
    assertSame(LocationRepositoryProvider.repository, LocationRepositoryProvider.repository)
  }

  /** Breaks if production does not use Nominatim by default. */
  @Test
  fun repository_isNominatimByDefault() {
    assertTrue(LocationRepositoryProvider.repository is NominatimLocationRepository)
  }

  /** Breaks if a repository assigned by a test is not the one returned. */
  @Test
  fun repository_canBeReplacedByAFake() {
    val fake = LocationRepository { emptyList() }

    LocationRepositoryProvider.repository = fake

    assertSame(fake, LocationRepositoryProvider.repository)
  }

  /** Breaks if reset does not bring back the shared Nominatim instance. */
  @Test
  fun reset_goesBackToTheSharedNominatimRepository() {
    val nominatim = LocationRepositoryProvider.repository
    LocationRepositoryProvider.repository = LocationRepository { emptyList() }

    LocationRepositoryProvider.reset()

    assertSame(nominatim, LocationRepositoryProvider.repository)
  }
}
