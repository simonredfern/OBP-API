package code.api.v7_0_0

import code.api.util.ErrorMessages.InvalidUri
import code.api.v6_0_0.V600ServerSetup
import code.setup.APIResponse
import com.openbankproject.commons.util.ApiVersion
import org.scalatest.Tag

/**
 * The older endpoints that grant or revoke account access without naming the caller's view in the URL.
 * v5.1.0 replaced them with endpoints that do, at /banks/BANK_ID/accounts/ACCOUNT_ID/views/VIEW_ID/account-access/...
 * Each request is sent without a login, so nothing is changed: a response other than the catch-all 404 means a handler served it.
 */
class OldViewAccessEndpointsTest extends V600ServerSetup {

  object VersionOfApi extends Tag(ApiVersion.v7_0_0.toString)

  private val bankId = testBankId1.value
  private val accountId = testAccountId0.value

  private case class OldRequest(verb: String, ownVersion: String, path: List[String])

  private val oldRequests = List(
    OldRequest("POST", "v4.0.0", List("banks", bankId, "accounts", accountId, "account-access", "grant")),
    OldRequest("POST", "v4.0.0", List("banks", bankId, "accounts", accountId, "account-access", "revoke")),
    OldRequest("PUT", "v4.0.0", List("banks", bankId, "accounts", accountId, "account-access")),
    OldRequest("POST", "v4.0.0", List("banks", bankId, "accounts", accountId, "user-account-access")),
    OldRequest("POST", "v1.2.1", List("banks", bankId, "accounts", accountId, "permissions", "a-provider", "a-user", "views")),
    OldRequest("POST", "v1.2.1", List("banks", bankId, "accounts", accountId, "permissions", "a-provider", "a-user", "views", "owner")),
    OldRequest("DELETE", "v1.2.1", List("banks", bankId, "accounts", accountId, "permissions", "a-provider", "a-user", "views", "owner")),
    OldRequest("DELETE", "v1.2.1", List("banks", bankId, "accounts", accountId, "permissions", "a-provider", "a-user", "views"))
  )

  private def send(version: String, oldRequest: OldRequest): APIResponse = {
    val request = oldRequest.path.foldLeft(baseRequest / "obp" / version)(_ / _)
    oldRequest.verb match {
      case "POST" => makePostRequest(request, "{}")
      case "PUT" => makePutRequest(request, "{}")
      case "DELETE" => makeDeleteRequest(request)
    }
  }

  private def isServed(response: APIResponse): Boolean =
    !(response.code == 404 && response.body.toString.contains(InvalidUri.take(20)))

  Feature("The old view access endpoints") {
    Scenario("are served at their own version", VersionOfApi) {
      oldRequests.foreach { oldRequest =>
        withClue(s"${oldRequest.verb} /obp/${oldRequest.ownVersion}/${oldRequest.path.mkString("/")}: ") {
          isServed(send(oldRequest.ownVersion, oldRequest)) should equal(true)
        }
      }
    }

    Scenario("are not served at v6.0.0 or v7.0.0", VersionOfApi) {
      for (oldRequest <- oldRequests; version <- List("v6.0.0", "v7.0.0")) {
        withClue(s"${oldRequest.verb} /obp/$version/${oldRequest.path.mkString("/")}: ") {
          val response = send(version, oldRequest)
          response.code should equal(404)
          isServed(response) should equal(false)
        }
      }
    }

    Scenario("the endpoints that name the caller's view are still served at v6.0.0 and v7.0.0", VersionOfApi) {
      for (action <- List("grant", "revoke"); version <- List("v6.0.0", "v7.0.0")) {
        val request = List("banks", bankId, "accounts", accountId, "views", "owner", "account-access", action)
          .foldLeft(baseRequest / "obp" / version)(_ / _)
        withClue(s"POST /obp/$version/.../views/owner/account-access/$action: ") {
          isServed(makePostRequest(request, "{}")) should equal(true)
        }
      }
    }
  }
}
