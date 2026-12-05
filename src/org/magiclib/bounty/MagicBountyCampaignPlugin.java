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
        if (getBountyKeyForInteractionTarget(interactionTarget) != null
                || isOpenNeutralizationBountyFleet(interactionTarget)) {
            return new PluginPick<InteractionDialogPlugin>(new MagicBountyFleetInteractionDialogPlugin(), PickPriority.MOD_SPECIFIC);
        } else {
            return super.pickInteractionDialogPlugin(interactionTarget);
        }
    }

    /**
     * Whether the target is the fleet of a neutralization bounty that hasn't ended yet, even if its flagship is gone.
     * The bounty succeeds once the fleet is down to a third of its fleet points, and {@link MagicBountyFleetEncounterContext}
     * gives the item rewards in that battle. Without this, a fleet that lost its flagship earlier would get the
     * game's default dialog and no item rewards.
     */
    private static boolean isOpenNeutralizationBountyFleet(SectorEntityToken interactionTarget) {
        if (!(interactionTarget instanceof CampaignFleetAPI)) return false;

        CampaignFleetAPI fleet = (CampaignFleetAPI) interactionTarget;

        for (ActiveBounty bounty : MagicBountyCoordinator.getInstance().getActiveBounties().values()) {
            MagicBountyLoader.JobType jobType = bounty.getSpec().job_type;

            if (jobType != MagicBountyLoader.JobType.Neutralization && jobType != MagicBountyLoader.JobType.Neutralisation) continue;
            if (bounty.getStage() != ActiveBounty.Stage.NotAccepted && bounty.getStage() != ActiveBounty.Stage.Accepted) continue;

            if (fleet.hasTag(bounty.getKey())) {
                return true;
            }
        }

        return false;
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
     * Whether the player is interacting with a fleet whose flagship has an active bounty.
     * Returns the bounty key if there is one.
     */
    @Nullable
    private static String getBountyKeyForInteractionTarget(SectorEntityToken interactionTarget) {
        Collection<ActiveBounty> bounties = MagicBountyCoordinator.getInstance().getActiveBounties().values();

        if (!bounties.isEmpty() && interactionTarget instanceof CampaignFleetAPI) {
            for (ActiveBounty bounty : bounties) {
                if (bounty.getFlagshipId() != null) {
                    FleetMemberAPI flagship = ((CampaignFleetAPI) interactionTarget).getFlagship();
                    if (flagship != null && bounty.getFlagshipId().equals(flagship.getId())) {
                        return bounty.getKey();
                    }
                }
            }
        }

        return null;
    }
}
