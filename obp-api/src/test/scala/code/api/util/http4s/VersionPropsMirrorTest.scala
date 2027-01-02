package code.api.util.http4s

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import code.api.util.APIUtil
import code.api.util.ErrorMessages.ApiVersionNotSupported
import code.setup.ServerSetupWithTestData
import org.http4s.{Method, Request, Uri}
import org.scalatest.Tag

/**
 * With api_disabled_versions or api_enabled_versions set, each OBP version that is switched off answers nothing, and each one left on still serves exactly what its resource docs list.
 *
 * Both props are read when OBP-API starts, so this test needs a JVM of its own, started with one of them set (for example OBP_API_DISABLED_VERSIONS=[OBPv4.0.0]).
 * It is tagged PropGatedVersions, which pom.xml leaves out of the ordinary runs. See the Glossary Item "API Versions and Endpoints".
 */
class VersionPropsMirrorTest extends ServerSetupWithTestData with ResourceDocsMirrorCheck {

  object PropGatedVersions extends Tag("PropGatedVersions")

  private lazy val switchedOff = versions.filterNot(APIUtil.versionIsAllowed)
  private lazy val leftOn = versions.filter(APIUtil.versionIsAllowed)

  Feature("The OBP versions switched off with api_disabled_versions or api_enabled_versions") {
    Scenario("the props switch at least one OBP version off", PropGatedVersions) {
      withClue("Start this test with api_disabled_versions or api_enabled_versions set: ") {
        switchedOff should not be empty
      }
    }

    Scenario("a version switched off serves none of the endpoints", PropGatedVersions) {
      val problems = for (version <- switchedOff; (verb, url) <- samples if served(verb, version, url))
        yield s"MIRROR ${version.apiShortVersion} is switched off but serves $verb $url"
      problems.foreach(println)
      withClue(s"\n${problems.size} problems\n") {
        problems shouldBe empty
      }
    }

    Scenario("the resource docs of a version switched off are refused", PropGatedVersions) {
      val prefix = leftOn.lastOption.getOrElse(versions.last)
      switchedOff.foreach { version =>
        val request = Request[IO](Method.GET, Uri.unsafeFromString(s"/obp/${prefix.apiShortVersion}/resource-docs/${version.apiShortVersion}/obp"))
        val response = Http4sApp.httpApp.run(request).unsafeRunSync()
        withClue(s"resource docs of ${version.apiShortVersion}: ") {
          response.status.code should equal(400)
          response.as[String].unsafeRunSync() should include(ApiVersionNotSupported)
        }
      }
    }
  }

  Feature("The OBP versions left on") {
    Scenario("each serves exactly what its resource docs list, the endpoints of the versions switched off included", PropGatedVersions) {
      val problems = leftOn.flatMap(problemsAt(_, samples))
      problems.foreach(println)
      withClue(s"\n${problems.size} problems\n") {
        problems shouldBe empty
      }
    }
  }
}
