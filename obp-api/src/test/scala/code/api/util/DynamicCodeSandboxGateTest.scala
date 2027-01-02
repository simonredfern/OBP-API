package code.api.util

import code.setup.{EnvVarOverride, ServerSetup}

/**
 * Nothing confines user-supplied code: Java 24 removed the Security Manager, and the JavaScript context can reach any Java class. So compiling or running such code, in Scala, Java or JavaScript, needs a second, explicit consent: allow_user_generated_scala_code_without_sandbox=true as well as allow_user_generated_scala_code=true.
 */
class DynamicCodeSandboxGateTest extends ServerSetup with EnvVarOverride {

  private val trivial = """ () => 1 """

  Feature("compiling user-supplied code needs explicit consent, because nothing can confine it") {

    // The suite's own environment sets both switches on (see run_tests_parallel.sh and the
    // workflows' Setup-props step), and an env var always wins over setPropsValues - see
    // APIUtil.getPropsValue. withEnvOverride forces the relevant one out of the way so the
    // "false" this scenario is about actually takes effect.
    Scenario("Scala is refused when consent was not given") {
      withEnvOverride("OBP_ALLOW_USER_GENERATED_SCALA_CODE_WITHOUT_SANDBOX" -> "false") {
        setPropsValues(
          "allow_user_generated_scala_code" -> "true",
          "allow_user_generated_scala_code_without_sandbox" -> "false")

        val result = DynamicUtil.compileScalaCode[Function0[Int]](trivial)

        withClue("nothing confines user-supplied Scala, so compiling it must be refused until the operator opts in explicitly: ") {
          result.isDefined should equal(false)
        }
      }
    }

    Scenario("Java and JavaScript are refused when consent was not given, as Scala is") {
      withEnvOverride("OBP_ALLOW_USER_GENERATED_SCALA_CODE_WITHOUT_SANDBOX" -> "false") {
        setPropsValues(
          "allow_user_generated_scala_code" -> "true",
          "allow_user_generated_scala_code_without_sandbox" -> "false")

        val refusals = List(
          "a JavaScript connector method" -> DynamicUtil.createJsFunction("return 1;"),
          "a Java connector method" -> DynamicUtil.createJavaFunction("return 1;"),
          "a Java dynamic resource doc" -> DynamicUtil.createJavaHttp4sEndpoint("return 1;"))
        refusals.foreach { case (what, result) =>
          withClue(s"$what must be refused with OBP-50021: ") {
            result should equal(net.liftweb.common.Failure(ErrorMessages.DynamicCodeExecutionUnsandboxed))
          }
        }
      }
    }

    Scenario("allowed when the operator has explicitly accepted the unsandboxed risk") {
      setPropsValues(
        "allow_user_generated_scala_code" -> "true",
        "allow_user_generated_scala_code_without_sandbox" -> "true")

      val result = DynamicUtil.compileScalaCode[Function0[Int]](trivial)

      withClue("with the second switch on, the feature must still work - this gate is a consent " +
        "check, not a removal of the capability: ") {
        result.isDefined should equal(true)
      }
    }

    Scenario("the kill switch still wins on its own") {
      withEnvOverride("OBP_ALLOW_USER_GENERATED_SCALA_CODE" -> "false") {
        setPropsValues(
          "allow_user_generated_scala_code" -> "false",
          "allow_user_generated_scala_code_without_sandbox" -> "true")

        val result = DynamicUtil.compileScalaCode[Function0[Int]](trivial)

        withClue("the new switch must not become a way around the original kill switch: ") {
          result.isDefined should equal(false)
        }
      }
    }
  }
}
