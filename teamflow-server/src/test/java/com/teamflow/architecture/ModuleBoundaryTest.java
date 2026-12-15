package com.teamflow.architecture;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;

import java.util.Set;

/**
 * 模块边界门禁：控制器不得直接访问 Mapper；存量跨模块 Mapper 读取被冻结，
 * 新增跨模块读取必须通过模块接口/查询门面，不能继续扩充下面的例外清单。
 */
@AnalyzeClasses(packages = "com.teamflow", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryTest {

    // 审计整改前的存量跨模块只读依赖。仅允许减少，不允许新增。
    private static final Set<String> LEGACY_CROSS_MODULE_MAPPER_ACCESS = Set.of(
            "com.teamflow.auth.service.AuthService->com.teamflow.user.mapper.UserMapper",
            "com.teamflow.comment.CommentService->com.teamflow.project.mapper.ProjectMapper",
            "com.teamflow.comment.CommentService->com.teamflow.task.mapper.TaskMapper",
            "com.teamflow.config.JwtSessionValidator->com.teamflow.auth.mapper.RefreshSessionMapper",
            "com.teamflow.document.DocumentService->com.teamflow.project.mapper.ProjectMapper",
            "com.teamflow.document.DocumentService->com.teamflow.task.mapper.TaskMapper",
            "com.teamflow.invitation.service.InvitationService->com.teamflow.member.mapper.WorkspaceMemberMapper",
            "com.teamflow.invitation.service.InvitationService->com.teamflow.user.mapper.UserMapper",
            "com.teamflow.member.service.MemberService->com.teamflow.task.mapper.TaskMapper",
            "com.teamflow.notification.NotificationService->com.teamflow.comment.mapper.CommentMapper",
            "com.teamflow.notification.NotificationService->com.teamflow.member.mapper.WorkspaceMemberMapper",
            "com.teamflow.notification.NotificationService->com.teamflow.task.mapper.TaskMapper",
            "com.teamflow.realtime.RealtimeSessionJanitor->com.teamflow.auth.mapper.RefreshSessionMapper",
            "com.teamflow.realtime.StompAuthInterceptor->com.teamflow.member.mapper.WorkspaceMemberMapper",
            "com.teamflow.search.SearchService->com.teamflow.document.mapper.DocumentMapper",
            "com.teamflow.task.service.TaskService->com.teamflow.member.mapper.WorkspaceMemberMapper",
            "com.teamflow.task.service.TaskService->com.teamflow.project.mapper.ProjectMapper",
            "com.teamflow.user.service.UserService->com.teamflow.auth.mapper.RefreshSessionMapper",
            "com.teamflow.workspace.security.WorkspaceAccess->com.teamflow.member.mapper.WorkspaceMemberMapper",
            "com.teamflow.workspace.service.WorkspaceService->com.teamflow.member.mapper.WorkspaceMemberMapper");

    @ArchTest
    static final ArchRule controllersDoNotDependOnMappers =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("..controller..")
                    .should().dependOnClassesThat().resideInAPackage("..mapper..");

    @ArchTest
    static final ArchRule crossModuleMapperAccessIsFrozen =
            ArchRuleDefinition.classes()
                    .that().resideInAPackage("com.teamflow..")
                    .should(new ArchCondition<>("not access another module's Mapper unless allowlisted") {
                        @Override
                        public void check(JavaClass source, ConditionEvents events) {
                            String sourceModule = moduleOf(source);
                            if (sourceModule == null) {
                                return;
                            }
                            for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                                JavaClass target = dependency.getTargetClass();
                                if (!target.getSimpleName().endsWith("Mapper")
                                        || !target.getPackageName().startsWith("com.teamflow.")) {
                                    continue;
                                }
                                String targetModule = moduleOf(target);
                                if (targetModule == null || targetModule.equals(sourceModule)) {
                                    continue;
                                }
                                String edge = source.getName() + "->" + target.getName();
                                if (!LEGACY_CROSS_MODULE_MAPPER_ACCESS.contains(edge)) {
                                    events.add(new SimpleConditionEvent(source, false, edge));
                                }
                            }
                        }
                    });

    private static String moduleOf(JavaClass javaClass) {
        String prefix = "com.teamflow.";
        String packageName = javaClass.getPackageName();
        if (!packageName.startsWith(prefix)) {
            return null;
        }
        String remainder = packageName.substring(prefix.length());
        int dot = remainder.indexOf('.');
        return dot < 0 ? remainder : remainder.substring(0, dot);
    }
}
