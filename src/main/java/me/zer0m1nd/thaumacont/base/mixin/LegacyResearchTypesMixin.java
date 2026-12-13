package me.zer0m1nd.thaumacont.base.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** The configuration plugin remaps the old core API descriptors at these external call sites. */
@Pseudo
@Mixin(remap = false, targets = {
        "com.github.tc4auto.AutoResearchService",
        "com.github.tc4auto.ResearchSolver",
        "com.github.tc4auto.ResearchSolver$Tc4CatalogFacade",
        "com.github.tc4auto.bootstrap.AddonResearchBootstrap",
        "com.github.tc4auto.service.AspectUtils",
        "com.github.tc4auto.service.BatchQueue",
        "com.github.tc4auto.service.ContinuousMode",
        "com.github.tc4auto.service.GateCheck",
        "com.github.tc4auto.service.GateCheck$Context",
        "com.github.tc4auto.service.JobExecutor",
        "com.github.tc4auto.service.JobExecutor$Job",
        "com.github.tc4auto.service.LegacyNote",
        "com.github.tc4auto.service.NoteReader",
        "com.github.tc4auto.service.OneClickResearch",
        "com.github.tc4auto.service.ResearchGate",
        "com.github.tc4auto.service.SolveScheduler",
        "com.github.tc4auto.solver.adapter.Tc4CatalogAdapter",
        "com.github.tc4auto.solver.adapter.Tc4InputSnapshot",
        "com.github.tc4auto.solver.adapter.Tc4KnowledgeAdapter",
        "com.github.tc4auto.solver.adapter.Tc4NoteAdapter"
})
public abstract class LegacyResearchTypesMixin {}
