package builds

import jetbrains.buildServer.configs.kotlin.Project
import jetbrains.buildServer.configs.kotlin.sequential
import jetbrains.buildServer.configs.kotlin.toId
import jetbrains.buildServer.configs.kotlin.triggers.schedule
import jetbrains.buildServer.configs.kotlin.triggers.vcs

class Build(
    name: String,
    branchFilter: String,
    forPullRequests: Boolean,
    forNightly: Boolean = false,
    triggerRules: String? = null
) :
    Project({
      this.id(name.toId())
      this.name = name

      val complete = Empty("${name}-complete", "complete")

      val bts = sequential {
        if (forNightly) {
          dependentBuildType(SemgrepCheck("${name}-semgrep-check", "semgrep check"))
        } else if (forPullRequests) {
          parallel {
            dependentBuildType(SemgrepCheck("${name}-semgrep-check", "semgrep check"))
            dependentBuildType(
                VerifyMavenBuild(
                    "${name}-build",
                    "build",
                    "verify",
                    javaVersion = DEFAULT_JAVA_VERSION,
                ))
          }
        } else {
          dependentBuildType(
              VerifyMavenBuild(
                  "${name}-build",
                  "build",
                  "verify",
                  javaVersion = DEFAULT_JAVA_VERSION,
              ))
        }

        dependentBuildType(complete)
        if (!forPullRequests && !forNightly)
            dependentBuildType(Release("${name}-release", "release"))
      }

      bts.buildTypes().forEach {
        it.thisVcs()

        it.features {
          loginToECR()
          enableCommitStatusPublisher()
          if (forPullRequests) enablePullRequests()
        }

        buildType(it)
      }

      complete.triggers {
        if (forNightly) {
          vcs { enabled = false }

          schedule {
            this.branchFilter = branchFilter
            schedulingPolicy = daily {
              hour = 7
              minute = 0
            }
            triggerBuild = always()
            withPendingChangesOnly = false
            enforceCleanCheckout = true
            enforceCleanCheckoutForDependencies = true
          }
        } else {
          vcs {
            this.branchFilter = branchFilter
            this.triggerRules = triggerRules
          }
        }
      }
    })
