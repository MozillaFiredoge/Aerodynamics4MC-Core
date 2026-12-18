"""Measure shear-wave decay independently of rendering and compare obstacle wakes."""

import argparse
import ctypes as ct
import math
import os
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'tools'))
import benchmark_solver_dll as bench

PERIODIC = 4
FLOAT_PTR = ct.POINTER(ct.c_float)


def simulate(lib, nu, offline, wave):
    shape = (8, 32, 8) if wave else (48, 20, 16)
    cells = math.prod(shape)
    handle = ct.c_longlong()
    if not lib.aero_solver_create(*shape, 1.0, 1.0, ct.byref(handle)):
        raise RuntimeError(bench.native_error(lib))
    h = handle.value

    def require(ok):
        if not ok:
            raise RuntimeError(bench.native_error(lib))

    try:
        if offline:
            require(lib.aero_solver_enable_offline_mode(h))
        v = np.zeros((*shape, 4), dtype=np.float32)
        ptr = v.ctypes.data_as(FLOAT_PTR)
        if wave:
            k = 2 * math.pi / shape[1]
            basis = np.sin(k * np.arange(shape[1]))
            v[..., 0] = 0.004 * basis[None, :, None]
            require(lib.aero_solver_set_flow_state(h, ptr, v.size))
        else:
            mask = np.zeros(shape, dtype=np.uint8)
            mask[10:16, 7:13, 5:11] = 1
            require(lib.aero_solver_set_solid_mask(h, mask.ctypes.data_as(ct.POINTER(ct.c_uint8)), cells))
        boundary = bench.AeroBoundaryDesc(
            PERIODIC if wave else bench.AERO_SOLVER_BOUNDARY_WIND_TUNNEL, 0.05, 0, 0, 0, 1.225, nu
        )

        def advance(steps):
            require(lib.aero_solver_step_wind_tunnel(h, ct.byref(boundary), steps, ptr, v.size))
            if not np.isfinite(v).all():
                raise AssertionError("Non-finite field")
            if wave:
                return 2 * np.mean(v[..., 0] * basis[None, :, None])

        if wave:
            # Average adjacent ticks to suppress the alternating kinetic transient.
            # The centers of the two samples are still exactly 256 ticks apart.
            a = (advance(32) + advance(1)) / 2
            b = (advance(255) + advance(1)) / 2
            return -math.log(b / a) / (k * k * 256)
        advance(128)
        if lib.aero_solver_enable_offline_mode(h):
            raise AssertionError("Mode change accepted after the first step")
        return v
    finally:
        lib.aero_solver_destroy(h)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--dll', required=True, type=Path)
    parser.add_argument('--cpu', action='store_true')
    args = parser.parse_args()
    os.environ['AERO_LBM_CPU_ONLY'] = '1' if args.cpu else '0'
    os.environ['AERO_LBM_REQUIRE_OPENCL'] = '0' if args.cpu else '1'
    lib = bench.load_library(args.dll.resolve())
    bench.configure_api(lib)
    for nu in (0.001, 0.003, 0.01):
        measured = simulate(lib, nu, True, True)
        print(bench.runtime_info(lib), f'wave target={nu:g} measured={measured:.7g}', flush=True)
        if not math.isclose(nu, measured, rel_tol=0.05):
            raise AssertionError("Shear decay outside 5% tolerance")
    fields = [simulate(lib, nu, True, False) for nu in (1e-5, 1e-3)]
    delta = np.max(np.abs(fields[0][..., :3] - fields[1][..., :3]))
    print(f'offline velocity difference {delta:g}')
    if delta < 1e-5:
        raise AssertionError("Viscosity change had no effect on the wake")
    # Fresh non-opted-in handles should retain the previous limiter.
    a, b = [simulate(lib, nu, False, False) for nu in (1e-5, 1e-3)]
    np.testing.assert_array_equal(a, b)


if __name__ == '__main__':
    main()
