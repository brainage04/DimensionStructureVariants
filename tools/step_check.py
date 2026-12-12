import statistics

NEIGHBOURS = 4
FRACTION = 0.2


def ratios(steps):
    out = []
    for i, step in enumerate(steps):
        near = steps[max(0, i - NEIGHBOURS):i] + steps[i + 1:i + 1 + NEIGHBOURS]
        median = statistics.median(near) if near else 0.0
        out.append(step / median if median > 0.0 else 1.0)
    return out


def repeated(steps):
    return [i for i, ratio in enumerate(ratios(steps)) if ratio < FRACTION]
