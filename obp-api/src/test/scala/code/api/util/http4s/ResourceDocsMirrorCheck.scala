package code.api.util.http4s

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import code.api.util.APIUtil.ResourceDoc
import code.api.util.ErrorMessages.InvalidUri
import code.api.util.ResourceDocRegistry
import code.setup.ServerSetupWithTestData
import com.openbankproject.commons.util.{ApiVersion, ScannedApiVersion}
import org.http4s.{Method, Request, Uri}

/**
 * Checks that the resource docs of each OBP version say exactly what that version serves. See the Glossary Item "API Versions and Endpoints".
 *
 * For every endpoint of every OBP version, it sends the endpoint's own template, under a version's prefix, through the whole application (Http4sApp.httpApp).
 * The request is expected to be served when a doc in that version's resource docs (ResourceDocRegistry.servedDocsFor) serves that URL, and to get the catch-all 404 otherwise.
 * Requests are sent without a login and without a body, so they change nothing.
 */
trait ResourceDocsMirrorCheck { self: ServerSetupWithTestData =>

  protected val versions: List[ScannedApiVersion] = List(
    ApiVersion.v1_2_1, ApiVersion.v1_3_0, ApiVersion.v1_4_0, ApiVersion.v2_0_0, ApiVersion.v2_1_0, ApiVersion.v2_2_0,
    ApiVersion.v3_0_0, ApiVersion.v3_1_0, ApiVersion.v4_0_0, ApiVersion.v5_0_0, ApiVersion.v5_1_0, ApiVersion.v6_0_0, ApiVersion.v7_0_0)

  /** Each version's own docs, each under the version that implements it. */
  protected lazy val ownDocs: List[ResourceDoc] = List(
    code.api.v1_2_1.Http4s121.Implementations1_2_1.orderedResourceDocs,
    code.api.v1_3_0.Http4s130.Implementations1_3_0.orderedResourceDocs,
    code.api.v1_4_0.Http4s140.Implementations1_4_0.orderedResourceDocs,
    code.api.v2_0_0.Http4s200.Implementations2_0_0.orderedResourceDocs,
    code.api.v2_1_0.Http4s210.Implementations2_1_0.orderedResourceDocs,
    code.api.v2_2_0.Http4s220.Implementations2_2_0.orderedResourceDocs,
    code.api.v3_0_0.Http4s300.Implementations3_0_0.orderedResourceDocs,
    code.api.v3_1_0.Http4s310.Implementations3_1_0.orderedResourceDocs,
    code.api.v4_0_0.Http4s400.Implementations4_0_0.orderedResourceDocs,
    code.api.v5_0_0.Http4s500.Implementations5_0_0.orderedResourceDocs,
    code.api.v5_1_0.Http4s510.Implementations5_1_0.orderedResourceDocs,
    code.api.v6_0_0.Http4s600.Implementations6_0_0.orderedResourceDocs,
    code.api.v7_0_0.Http4s700.Implementations7_0_0.orderedResourceDocs
  ).flatMap(_.toList)

  /** One sample request per verb and template, with the template's text standing in for each value. */
  protected lazy val samples: List[(String, String)] =
    ownDocs.map(doc => (doc.requestVerb.toUpperCase, doc.requestUrl)).distinct

  protected def request(verb: String, version: ScannedApiVersion, url: String): Request[IO] =
    Request[IO](Method.fromString(verb).fold(throw _, identity), Uri.unsafeFromString(s"/${version.urlPrefix}/${version.apiShortVersion}$url"))

  protected def routeOf(doc: ResourceDoc) = doc.http4sPartialFunction.flatMap(h => Option(h)).flatMap(_.route)

  /** True when a doc of the version's resource docs serves the URL. Each doc's route is asked under the doc's own version. */
  protected def documented(docs: Seq[ResourceDoc], verb: String, version: ScannedApiVersion, url: String): Option[ResourceDoc] =
    docs.find(doc => routeOf(doc).exists(_.isDefinedAt(request(verb, doc.implementedInApiVersion, url))))

  /**
   * True unless the application answers with the catch-all 404.
   * A response to HEAD has no body, so the catch-all 404 cannot be told apart by its message: a HEAD request names a real bank, and any 404 counts as not served.
   */
  protected def served(verb: String, version: ScannedApiVersion, url: String): Boolean =
    if (verb == "HEAD") {
      Http4sApp.httpApp.run(request(verb, version, url.replace("BANK_ID", testBankId1.value))).unsafeRunSync().status.code != 404
    } else {
      val response = Http4sApp.httpApp.run(request(verb, version, url)).unsafeRunSync()
      val body = response.as[String].unsafeRunSync()
      !(response.status.code == 404 && body.contains(InvalidUri.take(20)))
    }

  /** One line per sample the version serves but does not document, or documents but does not serve. */
  protected def problemsAt(version: ScannedApiVersion, someSamples: List[(String, String)]): List[String] = {
    val docs = ResourceDocRegistry.servedDocsFor(version)
    someSamples.flatMap { case (verb, url) =>
      (documented(docs, verb, version, url), served(verb, version, url)) match {
        case (Some(_), true) | (None, false) => None
        case (Some(doc), false) => Some(s"MIRROR ${version.apiShortVersion} documented, not served: $verb $url (${doc.implementedInApiVersion.apiShortVersion} ${doc.partialFunctionName})")
        case (None, true) =>
          val owners = ownDocs.filter(doc => doc.requestVerb.equalsIgnoreCase(verb) && doc.requestUrl == url)
            .map(doc => s"${doc.implementedInApiVersion.apiShortVersion} ${doc.partialFunctionName}").mkString(", ")
          Some(s"MIRROR ${version.apiShortVersion} served, not documented: $verb $url ($owners)")
      }
    }
  }

  protected def checkEveryVersion(someSamples: List[(String, String)]): Unit = {
    val problems = versions.flatMap(problemsAt(_, someSamples))
    problems.foreach(println)
    withClue(s"\n${problems.size} problems\n${problems.mkString("\n")}\n") {
      problems shouldBe empty
    }
  }

  /** The docs of one verb and template, oldest version first. */
  protected def docsOf(sample: (String, String)): List[ResourceDoc] =
    ownDocs.filter(doc => doc.requestVerb.toUpperCase == sample._1 && doc.requestUrl == sample._2)

  /** The verb and template implemented in the most versions. */
  protected lazy val overriddenSample: (String, String) = samples.maxBy(sample => docsOf(sample).map(_.implementedInApiVersion).distinct.size)
}
