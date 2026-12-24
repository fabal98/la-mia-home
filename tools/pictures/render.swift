import Metal; import Foundation; import CoreGraphics; import ImageIO; import UniformTypeIdentifiers
// usage: run shader.metal kernel out.png W H passes
let A = CommandLine.arguments, W = Int(A[4])!, H = Int(A[5])!, N = Int(A[6])!
let dev = MTLCreateSystemDefaultDevice()!, q = dev.makeCommandQueue()!
let lib = try! dev.makeLibrary(source: String(contentsOfFile: A[1], encoding: .utf8), options: nil)
let pipe = try! dev.makeComputePipelineState(function: lib.makeFunction(name: A[2])!)
let acc = dev.makeBuffer(length: W*H*16, options: .storageModeShared)!
memset(acc.contents(), 0, W*H*16)
let T = 64
for p in 0..<N { var y = 0
  while y < H { let cb = q.makeCommandBuffer()!, e = cb.makeComputeCommandEncoder()!
    e.setComputePipelineState(pipe); e.setBuffer(acc, offset: 0, index: 0)
    var u: [Int32] = [Int32(W), Int32(H), Int32(p), Int32(y)]; e.setBytes(&u, length: 16, index: 1)
    e.dispatchThreads(MTLSize(width: W, height: min(T, H-y), depth: 1), threadsPerThreadgroup: MTLSize(width: 8, height: 8, depth: 1))
    e.endEncoding(); cb.commit(); cb.waitUntilCompleted(); if let x = cb.error { print("ERR", x); exit(1) }; y += T } }
let f = acc.contents().bindMemory(to: Float.self, capacity: W*H*4)
var out = [UInt8](repeating: 255, count: W*H*4)
func aces(_ x: Float) -> Float { let v = max(0, x); return min(1, (v*(2.51*v+0.03))/(v*(2.43*v+0.59)+0.14)) }
for i in 0..<W*H { for c in 0..<3 { let v = pow(aces(f[i*4+c]/max(f[i*4+3], 1e-6)), 1/2.2)*255 + Float.random(in: -0.5...0.5) + 0.5; out[i*4+c] = UInt8(max(0, min(255, v))) } }
var see = false
for i in 0..<W*H { let a = f[i*4+3]/Float(N); if a < 0.9999 { see = true }; out[i*4+3] = UInt8(max(0, min(255, a*255+0.5))) }
let img = CGImage(width: W, height: H, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: W*4, space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGBitmapInfo(rawValue: see ? CGImageAlphaInfo.last.rawValue : CGImageAlphaInfo.noneSkipLast.rawValue), provider: CGDataProvider(data: Data(out) as CFData)!, decode: nil, shouldInterpolate: false, intent: .defaultIntent)!
let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: A[3]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(d, img, nil); CGImageDestinationFinalize(d)
