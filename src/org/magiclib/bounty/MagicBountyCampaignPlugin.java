package org.magiclib.bounty;

import com.fs.starfarer.api.PluginPick;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * Tells the game engine to use {@link MagicBountyFleetInteractionDialogPlugin} for battles with bounty fleets.
 */
public class MagicBountyCampaignPlugin extends BaseCampaignPlugin {
    @Override
    public String getId() {
        return "Magic_BountyCampaignPlugin";
    }

    @Override
    public boolean isTransient() {
        return true;
    }

    @Override
    public PluginPick<InteractionDialogPlugin> pickInteractionDialogPlugin(SectorEntityToken interactionTarget) {
        if (getBountyKeyForInteractionTarget(interactionTarget) != null) {
            return new PluginPick<InteractionDialogPlugin>(new MagicBountyFleetInteractionDialogPlugin(), PickPriority.MOD_SPECIFIC);
        } else {
            return super.pickInteractionDialogPlugin(interactionTarget);
        }
    }

    @Override
    public PluginPick<BattleCreationPlugin> pickBattleCreationPlugin(SectorEntityToken opponent) {
        String bountyKey = getBountyKeyForInteractionTarget(opponent);

        if (bountyKey != null) {
            return new PluginPick<BattleCreationPlugin>(new MagicBountyBattleCreationPlugin(bountyKey), PickPriority.MOD_SPECIFIC);
        } else {
            return super.pickBattleCreationPlugin(opponent);
        }
    }

    /**
     * Returns the active bounty key if the target fleet's flagship has an active bounty, or if it is the fleet of an
     * open neutralization bounty even after its flagship has been destroyed/disabled.
     * Neutralization succeeds once the fleet is down to a third of its fleet points, so both the interaction dialog
     * ({@link MagicBountyFleetEncounterContext}) and battle creation ({@link MagicBountyBattleCreationPlugin}) must
     * still be picked for follow-up engagements.
     */
    @Nullable
    private static String getBountyKeyForInteractionTarget(SectorEntityToken interactionTarget) {
        Collection<ActiveBounty> bounties = MagicBountyCoordinator.getInstance().getActiveBounties().values();

        if (!bounties.isEmpty() && interactionTarget instanceof CampaignFleetAPI) {
            CampaignFleetAPI fleet = (CampaignFleetAPI) interactionTarget;
            FleetMemberAPI flagship = fleet.getFlagship();

            for (ActiveBounty bounty : bounties) {
                if (flagship != null && bounty.getFlagshipId() != null && bounty.getFlagshipId().equals(flagship.getId())) {
                    return bounty.getKey();
                }
            }

            for (ActiveBounty bounty : bounties) {
                MagicBountyLoader.JobType jobType = bounty.getSpec().job_type;
                if (jobType != MagicBountyLoader.JobType.Neutralization && jobType != MagicBountyLoader.JobType.Neutralisation) continue;
                if (bounty.getStage() != ActiveBounty.Stage.NotAccepted && bounty.getStage() != ActiveBounty.Stage.Accepted) continue;

                if (fleet.hasTag(bounty.getKey())) {
                    return bounty.getKey();
                }
            }
        }

        return null;
    }
}
