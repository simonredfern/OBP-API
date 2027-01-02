package code.api.util.http4s

import cats.effect.unsafe.implicits.global
import code.api.util.ResourceDocRegistry
import com.openbankproject.commons.util.ApiVersion
import code.setup.ServerSetupWithTestData
import org.scalatest.Tag

/** The resource docs of each OBP version say exactly what that version serves, with the default props and with endpoints switched off or on. */
class ResourceDocsMirrorServedEndpointsTest extends ServerSetupWithTestData with ResourceDocsMirrorCheck {

  object ResourceDocsMirrorTag extends Tag("ResourceDocsMirror")

  Feature("The resource docs of each OBP version say exactly what that version serves") {
    versions.foreach { version =>
      Scenario(s"${version.apiShortVersion}: served if and only if documented", ResourceDocsMirrorTag) {
        val problems = problemsAt(version, samples)
        problems.foreach(println)
        withClue(s"\n${problems.size} problems\n") {
          problems shouldBe empty
        }
      }
    }
  }

  Feature("An endpoint switched off with api_disabled_endpoints is neither documented nor served, at any version") {
    Scenario("the newest of several versions of an endpoint is disabled", ResourceDocsMirrorTag) {
      setPropsValues("api_disabled_endpoints" -> s"[${docsOf(overriddenSample).last.operationId}]")
      checkEveryVersion(List(overriddenSample))
    }

    Scenario("an older one of several versions of an endpoint is disabled", ResourceDocsMirrorTag) {
      setPropsValues("api_disabled_endpoints" -> s"[${docsOf(overriddenSample).head.operationId}]")
      checkEveryVersion(List(overriddenSample))
    }

    Scenario("an older endpoint that newer versions inherit is disabled", ResourceDocsMirrorTag) {
      val sample = samples.find(sample => docsOf(sample).map(_.implementedInApiVersion) == List(ApiVersion.v3_1_0)).get
      setPropsValues("api_disabled_endpoints" -> s"[${docsOf(sample).head.operationId}]")
      checkEveryVersion(List(sample))
    }
  }

  Feature("An endpoint switched off with api_disabled_endpoints is gone from every version, the resource docs and Swagger included") {
    Scenario("OBPv6.0.0-getBanks is disabled", ResourceDocsMirrorTag) {
      val disabled = "OBPv6.0.0-getBanks"
      val docsPages = List(ApiVersion.v6_0_0, ApiVersion.v7_0_0).flatMap { version =>
        List(s"/obp/v7.0.0/resource-docs/${version.apiShortVersion}/obp?functions=getBanks", s"/obp/v7.0.0/resource-docs/${version.apiShortVersion}/swagger?functions=getBanks")
      }
      def body(path: String): String = Http4sApp.httpApp.run(org.http4s.Request[cats.effect.IO](org.http4s.Method.GET, org.http4s.Uri.unsafeFromString(path))).unsafeRunSync().as[String].unsafeRunSync()

      Given("before it is disabled, the resource docs and Swagger of v6.0.0 and v7.0.0 list it, and v6.0.0 and v7.0.0 serve GET /banks")
      docsPages.foreach(path => withClue(s"$path: ")(body(path) should include(disabled)))
      served("GET", ApiVersion.v6_0_0, "/banks") shouldBe true
      served("GET", ApiVersion.v7_0_0, "/banks") shouldBe true

      When(s"api_disabled_endpoints=[$disabled]")
      setPropsValues("api_disabled_endpoints" -> s"[$disabled]")

      Then("no version lists it")
      versions.foreach(version => withClue(s"${version.apiShortVersion}: ")(ResourceDocRegistry.servedDocsFor(version).map(_.operationId) should not contain disabled))
      And("the resource docs and Swagger leave it out")
      docsPages.foreach(path => withClue(s"$path: ")(body(path) should not include disabled))
      And("GET /banks gets the catch-all 404 at v6.0.0 and v7.0.0, where it was the endpoint served")
      served("GET", ApiVersion.v6_0_0, "/banks") shouldBe false
      served("GET", ApiVersion.v7_0_0, "/banks") shouldBe false
      And("v5.1.0 still serves GET /banks with its own getBanks, a different endpoint with its own operation id")
      served("GET", ApiVersion.v5_1_0, "/banks") shouldBe true
    }
  }

  Feature("With api_enabled_endpoints set, only those endpoints are documented and served") {
    Scenario("two endpoints are enabled", ResourceDocsMirrorTag) {
      val older = samples.find(sample => docsOf(sample).map(_.implementedInApiVersion) == List(ApiVersion.v3_1_0)).get
      setPropsValues("api_enabled_endpoints" -> s"[${docsOf(older).head.operationId},${docsOf(overriddenSample).last.operationId}]")
      checkEveryVersion(List(older, overriddenSample) ++ samples.filter(sample => docsOf(sample).exists(_.implementedInApiVersion == ApiVersion.v4_0_0)))
    }
  }
}
