package kz.sitetracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RolesAndStatsTest {

    private val t = Instant.EPOCH

    private fun user(id: Int, role: Role = Role.USER) = User(id, "u$id@test.dev", "User $id", role, t)

    private fun site(id: Int, ownerId: Int, status: SiteStatus = SiteStatus.ACTIVE) =
        Site(id, "Site $id", null, null, null, null, status, ownerId, "Owner", 0, t, t)

    private fun issue(id: Int, siteOwnerId: Int, authorId: Int, status: IssueStatus = IssueStatus.OPEN) =
        Issue(id, "Issue $id", null, Severity.LOW, status, 1, "Site", siteOwnerId, authorId, "Author", t, t)

    @Test
    fun guestCanManageNothing() {
        val guest: User? = null
        assertFalse(guest.canManage(site(1, ownerId = 1)))
        assertFalse(guest.canManage(issue(1, siteOwnerId = 1, authorId = 1)))
    }

    @Test
    fun onlyTheOwnerOrAnAdminManagesASite() {
        assertTrue(user(1).canManage(site(1, ownerId = 1)))
        assertFalse(user(2).canManage(site(1, ownerId = 1)))
        assertTrue(user(2, Role.ADMIN).canManage(site(1, ownerId = 1)))
    }

    @Test
    fun anIssueIsManagedByItsAuthorTheSiteOwnerOrAnAdmin() {
        val issue = issue(1, siteOwnerId = 10, authorId = 20)
        assertTrue("author", user(20).canManage(issue))
        assertTrue("site owner", user(10).canManage(issue))
        assertTrue("admin", user(30, Role.ADMIN).canManage(issue))
        assertFalse("somebody else", user(40).canManage(issue))
    }

    @Test
    fun sessionUserIsOnlyThereWhenAuthenticated() {
        assertNull(Session.Guest.user)
        assertNull((null as Session?).user)
        assertEquals(7, Session.Authenticated(user(7)).user?.id)
    }

    @Test
    fun dashboardCountsOnlyMySitesAndTheirUnresolvedIssues() {
        val me = user(1)
        val sites = listOf(
            site(1, 1, SiteStatus.ACTIVE), site(2, 1, SiteStatus.ACTIVE), site(3, 1, SiteStatus.PAUSED),
            site(4, 99, SiteStatus.COMPLETED)
        )
        val issues = listOf(
            issue(1, siteOwnerId = 1, authorId = 5),
            issue(2, siteOwnerId = 1, authorId = 5, status = IssueStatus.IN_PROGRESS),
            issue(3, siteOwnerId = 1, authorId = 5, status = IssueStatus.RESOLVED),
            issue(4, siteOwnerId = 99, authorId = 1)
        )

        val stats = computeStats(me, sites, issues)

        assertEquals(3, stats.totalSites)
        assertEquals(2, stats.sitesByStatus[SiteStatus.ACTIVE])
        assertEquals(1, stats.sitesByStatus[SiteStatus.PAUSED])
        assertEquals(0, stats.sitesByStatus[SiteStatus.COMPLETED])
        assertEquals("resolved and other people's sites do not count", 2, stats.openIssues)
    }

    @Test
    fun unknownServerValuesFallBackInsteadOfCrashing() {
        assertEquals(SiteStatus.ACTIVE, SiteStatus.parse("SOMETHING_NEW"))
        assertEquals(Severity.LOW, Severity.parse(null))
        assertEquals(IssueStatus.OPEN, IssueStatus.parse("???"))
        assertEquals(Role.USER, Role.parse("SUPERHERO"))
        assertEquals(Role.ADMIN, Role.parse("ADMIN"))
    }

    @Test
    fun siteLocationAndPlaceText() {
        assertFalse(site(1, 1).hasLocation)
        assertTrue(site(1, 1).copy(city = "Almaty").hasLocation)
        assertTrue(site(1, 1).copy(latitude = 1.0, longitude = 2.0).hasLocation)
        assertFalse(site(1, 1).copy(city = "  ").hasLocation == true)
        assertEquals("1 Abay Ave, Almaty", site(1, 1).copy(address = "1 Abay Ave", city = "Almaty").place)
        assertEquals("Almaty", site(1, 1).copy(address = " ", city = "Almaty").place)
    }
}
