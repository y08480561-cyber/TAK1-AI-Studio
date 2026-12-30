package com.vibe.app

import android.app.Application
import android.content.Context
import com.vibe.app.data.database.VibeDatabase
import com.vibe.app.data.datastore.SettingDataSource
import com.vibe.app.data.repository.ChatRepository
import com.vibe.app.data.repository.ProjectRepository
import com.vibe.app.data.repository.SettingRepository
import com.vibe.app.feature.agent.AgentLoopCoordinator
import com.vibe.app.feature.agent.AgentToolRegistry
import com.vibe.app.feature.agent.ProviderAgentGateway
import com.vibe.app.feature.build.BuildPipeline
import com.vibe.app.feature.pastebuild.PasteBuildEngine
import com.vibe.app.feature.project.ProjectWorkspaceManager

class AppContainer(context: Context) {
    val database: VibeDatabase = VibeDatabase.getInstance(context)
    val settingDataSource: SettingDataSource = SettingDataSource(context)
    val settingRepository: SettingRepository = SettingRepository(database, settingDataSource)
    val projectRepository: ProjectRepository = ProjectRepository(database)
    val chatRepository: ChatRepository = ChatRepository(database)
    val workspaceManager: ProjectWorkspaceManager = ProjectWorkspaceManager(context)
    val buildPipeline: BuildPipeline = BuildPipeline(workspaceManager)
    val pasteBuildEngine: PasteBuildEngine = PasteBuildEngine(workspaceManager, projectRepository, buildPipeline)
    val gateway: ProviderAgentGateway = ProviderAgentGateway()
    val toolRegistry: AgentToolRegistry = AgentToolRegistry(workspaceManager, projectRepository, buildPipeline)
    val agentLoop: AgentLoopCoordinator = AgentLoopCoordinator(
        settingRepository = settingRepository,
        projectRepository = projectRepository,
        chatRepository = chatRepository,
        workspace = workspaceManager,
        toolRegistry = toolRegistry,
        gateway = gateway,
        buildPipeline = buildPipeline
    )
}

class VibeApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
