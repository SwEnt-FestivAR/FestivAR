// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.people

import com.android.festivar.model.user.User
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The users are split into categories in the order they are shown by the
 * [com.android.festivar.ui.components.people.UserList].
 */
class UserListCategorizeTest {

  private val unknown = "Unknown"
  private val ana = User("u1", name = "Ana")
  private val ben = User("u2", name = "Ben")
  private val cleo = User("u3", name = "Cleo")

  private fun categorize(users: List<User>, categories: Map<User, String?>) =
      com.android.festivar.ui.components.people.categorize(users, { categories[it] }, unknown)

  /**
   * Breaks if, without categoryOf, the users are not in a single category without header, in their
   * order.
   */
  @Test
  fun withoutCategoryOfAllUsersAreInOneCategoryWithoutHeader() {
    assertEquals(
        listOf(UserCategory(null, listOf(ben, ana))),
        com.android.festivar.ui.components.people.categorize(listOf(ben, ana), null, unknown),
    )
  }

  /**
   * Breaks if the categories are not in their order of first appearance, or the users change order
   * inside them.
   */
  @Test
  fun keepsTheOrderOfCategoriesAndOfUsers() {
    val categories = mapOf(ana to "Volunteers", ben to "Organizer", cleo to "Volunteers")

    assertEquals(
        listOf(
            UserCategory("Volunteers", listOf(ana, cleo)),
            UserCategory("Organizer", listOf(ben)),
        ),
        categorize(listOf(ana, ben, cleo), categories),
    )
  }

  /**
   * Breaks if users without a category are not put in the last category, even when they come first.
   */
  @Test
  fun usersWithoutCategoryGoInTheLastCategory() {
    assertEquals(
        listOf(UserCategory("Organizer", listOf(ben)), UserCategory(unknown, listOf(ana))),
        categorize(listOf(ana, ben), mapOf(ana to null, ben to "Organizer")),
    )
  }

  /** Breaks if a category named like the last one is shown twice instead of merged with it. */
  @Test
  fun aCategoryNamedLikeTheLastOneIsMergedWithIt() {
    val categories = mapOf(ana to null, ben to unknown, cleo to "Organizer")

    assertEquals(
        listOf(UserCategory("Organizer", listOf(cleo)), UserCategory(unknown, listOf(ana, ben))),
        categorize(listOf(ana, ben, cleo), categories),
    )
  }

  /** Breaks if no users give a category, or a plain list without users loses its empty category. */
  @Test
  fun noUsersGiveNoCategoryButOneEmptyWithoutCategoryOf() {
    assertEquals(emptyList<UserCategory>(), categorize(emptyList(), emptyMap()))
    assertEquals(
        listOf(UserCategory(null, emptyList())),
        com.android.festivar.ui.components.people.categorize(emptyList(), null, unknown),
    )
  }
}
