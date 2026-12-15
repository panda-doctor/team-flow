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

/**
 * 模块边界门禁：控制器不得直接访问 Mapper；任何跨模块 Mapper 访问都必须通过所属模块的 API 接口。
 */
@AnalyzeClasses(packages = "com.teamflow", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryTest {

    @ArchTest
    static final ArchRule controllersDoNotDependOnMappers =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("..controller..")
                    .should().dependOnClassesThat().resideInAPackage("..mapper..");

    @ArchTest
    static final ArchRule crossModuleMapperAccessIsForbidden =
            ArchRuleDefinition.classes()
                    .that().resideInAPackage("com.teamflow..")
                    .should(new ArchCondition<>("not access another module's Mapper") {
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
                                events.add(new SimpleConditionEvent(source, false, edge));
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
