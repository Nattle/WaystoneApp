#!/usr/bin/env python3
"""Capture polygon vertices by compiling the actual tagged PopTracker renderer functions.

Only the SDL drawing boundary is replaced; formulas, color handling and rotation are upstream code.
The resulting fixture checks Waystone's independent Compose implementation without requiring SDL.
"""
import argparse
import json
from pathlib import Path
import subprocess
import tempfile


def function(source, name):
    start = source.index(name)
    start = source.rfind("\n", 0, start) + 1
    opening = source.index("{", start)
    depth = 1
    end = opening + 1
    while depth:
        depth += (source[end] == "{") - (source[end] == "}")
        end += 1
    return source[start:end]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--upstream", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    revision = "575ee4b29be8e555b7bfa4895e4206f246b399be"
    source = subprocess.check_output(["git", "-C", str(args.upstream), "show", revision + ":src/uilib/drawhelper.cpp"], text=True)
    prefix = r'''
#include <cstdint>
#include <cmath>
#include <iterator>
#include <iostream>
#include <vector>
#include <iomanip>
using Orientation = enum class Direction { UNSPECIFIED, NORTH, SOUTH, EAST, WEST };
struct Position { int left, top; };
struct Size { int width, height; };
struct Widget { struct Color { uint8_t r,g,b,a;
    bool operator==(const Color& c) const {return r==c.r&&g==c.g&&b==c.b&&a==c.a;}
}; };
using SDL_Color=Widget::Color;
using Renderer=void*;
struct SDL_FPoint {float x,y;};
struct SDL_Vertex {SDL_FPoint position; SDL_Color color; SDL_FPoint tex_coord;};
std::vector<SDL_FPoint> first;
void SDL_RenderGeometry(Renderer,void*,const SDL_Vertex* vertices,int count,const int*,int) {
    if(first.empty()) for(int i=0;i<count;++i) first.push_back(vertices[i].position);
}
'''
    functions = "\n".join(function(source, name) for name in ("rotateVertices(", "cycleColors(", "drawTrapezoid(", "drawTriangle(", "drawConcaveKite("))
    suffix = r'''
int main() {
    std::cout << std::setprecision(9);
    const char* shapes[]={"Trapezoid","Triangle","ConcaveKite"};
    const char* directions[]={"North","South","East","West"};
    Widget::Color color{255,255,255,255};
    for(int shape=0;shape<3;++shape) for(int direction=0;direction<4;++direction)
    for(int radius: {9,17}) for(int border: {0,2,3}) {
        first.clear(); Position pos{-radius,-radius}; Size size{2*radius,2*radius};
        auto orientation=static_cast<Orientation>(direction+1);
        if(shape==0) drawTrapezoid(nullptr,pos,size,border,color,color,color,color,orientation);
        if(shape==1) drawTriangle(nullptr,pos,size,border,color,color,color,color,orientation);
        if(shape==2) drawConcaveKite(nullptr,pos,size,border,color,color,color,color,orientation);
        std::cout << shapes[shape] << "," << directions[direction] << "," << radius << "," << border;
        for(auto p:first) std::cout << "," << p.x << "," << p.y;
        std::cout << "\n";
    }
}
'''
    with tempfile.TemporaryDirectory() as directory:
        code = Path(directory) / "oracle.cpp"
        code.write_text(prefix + functions + suffix)
        binary = Path(directory) / "oracle"
        subprocess.run(["c++", "-std=c++17", "-O2", str(code), "-o", str(binary)], check=True)
        result = subprocess.check_output([str(binary)], text=True)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text("# PopTracker " + revision + " src/uilib/drawhelper.cpp; actual SDL vertex output\n" + result)
    print(f"Captured {len(result.splitlines())} upstream polygon cases in {args.output}")


if __name__ == "__main__":
    main()
