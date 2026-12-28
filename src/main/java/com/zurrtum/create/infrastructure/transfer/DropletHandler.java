package com.zurrtum.create.infrastructure.transfer;

import com.zurrtum.create.platform.FluidUnits;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * A foreign fluid handler, which counts in millibuckets, read and written in Create's droplets.
 *
 * <p>Upstream's {@link FluidInventoryWrapper} passes amounts through as they are: on Fabric both
 * sides count in droplets. Here every amount changes unit on the way, and doing it around the
 * handler keeps the wrapper's forty call sites as upstream wrote them.
 *
 * <p>Rounding follows {@link FluidUnits}: fluid may be lost, less than a millibucket at a time, and
 * is never made. An insertion offers whole millibuckets only. An extraction which is not a whole
 * number of them empties the last one entirely, because its caller already gave that amount away: a
 * pipe asks how much there is, fills the tanks at its other end, then removes what they took.
 */
record DropletHandler(ResourceHandler<FluidResource> handler) implements ResourceHandler<FluidResource> {
    private static final int UNIT = FluidUnits.DROPLETS_PER_MILLIBUCKET;

    @Override
    public int size() {
        return handler.size();
    }

    @Override
    public FluidResource getResource(int index) {
        return handler.getResource(index);
    }

    @Override
    public long getAmountAsLong(int index) {
        return toDroplets(handler.getAmountAsLong(index));
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        return toDroplets(handler.getCapacityAsLong(index, resource));
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return handler.isValid(index, resource);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        int offered = amount / UNIT;
        return offered == 0 ? 0 : handler.insert(index, resource, offered, transaction) * UNIT;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        int asked = (int) (((long) amount + UNIT - 1) / UNIT);
        return asked == 0 ? 0 : (int) Math.min(amount, (long) handler.extract(index, resource, asked, transaction) * UNIT);
    }

    private static long toDroplets(long millibuckets) {
        return Math.min(millibuckets, Long.MAX_VALUE / UNIT) * UNIT;
    }
}
