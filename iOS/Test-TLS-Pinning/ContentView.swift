//  Copyright (c) 2026 AustinSoft.com

import SwiftUI
import WebKit

struct ContentView: View {
	struct PinDisplay {
		let value: String
		let isValid: Bool

		init() {
			value = ""
			isValid = false
		}

		init(value: String, isValid: Bool) {
			self.value = value
			self.isValid = isValid
		}
	}

	enum ResultDisplay {
		case html(String)
		case error(String)
	}

	let urlSession: URLSession = URLSession(configuration: .ephemeral)
	let testAppName: String
	let host: String
	let expectedLeaf: String?
	let expectedRoot: String?

	let leafPin: PinDisplay
	let rootPin: PinDisplay
	let canTest: Bool

	@State private var result: ResultDisplay?
	@State private var isLoading: Bool = false

    var body: some View {
		VStack(spacing: 20) {
			Text(testAppName)
				.font(.title)
			HStack {
				VStack {
					Text("Host:").font(.headline)
					Text(host).font(.caption)
					if let expectedLeaf {
						Text("Expected Leaf:").font(.headline)
						Text(expectedLeaf).font(.caption)
					}
					if let expectedRoot {
						Text("Expected Root:").font(.headline)
						Text(expectedRoot).font(.caption)
					}
					if leafPin.isValid {
						Text("Leaf:").font(.headline)
						Text(leafPin.value).font(.caption)
					} else if expectedLeaf != nil {
						Text("Leaf:").font(.headline)
						Text(leafPin.value).font(.caption).foregroundStyle(.red)
					}
					if rootPin.isValid {
						Text("Root:").font(.headline)
						Text(rootPin.value).font(.caption)
					} else if expectedRoot != nil {
						Text("Root:").font(.headline)
						Text(rootPin.value).font(.caption).foregroundStyle(.red)
					}
				}
			}
			Spacer()
			Button(
				role: .confirm,
				action: {
					self.result = .html("Testing...")
					guard let url = URL(string: "https://\(host)/") else {
						self.result = .error("Invalid URL")
						return
					}
					self.isLoading = true
					urlSession.dataTask(with: url) { data, _, error in
						if let error {
							self.result = .error(error.localizedDescription)
						} else if let data, let htmlString = String(data: data, encoding: .utf8) {
							self.result = .html(htmlString)
						}
						self.isLoading = false
					}.resume()
				},
				label:{
					Text("Test")
						.font(
							.system(
								size: 24,
								weight: .bold,
								design: .default
							)
						)
				}
			).disabled(!canTest || isLoading)
			Spacer()

			if let result {
				switch result {
					case .error(let errorString):
					Text(errorString)
				case .html(let htmlString):
					Text(htmlString)
				}
			} else {
				Text("Tap 'Test' button to test")
			}
        }
        .padding()
    }

	init() {
		guard let testValues = Bundle.main.object(forInfoDictionaryKey: "AppTestValues") as? [String: Any],
			  let testAppName = testValues["Annotate"] as? String,
			  let host = testValues["Host"] as? String else {
			fatalError("AppTestValues is missing or invalid in Info.plist")
		}
		self.testAppName = testAppName
		self.host = host
		self.expectedLeaf = testValues["RealLeaf"] as? String
		self.expectedRoot = testValues["RealRoot"] as? String
		if let rootPin = testValues["TestRoot"] as? String {
			self.rootPin = PinDisplay(value: rootPin, isValid: rootPin == expectedRoot)
		} else {
			self.rootPin = PinDisplay(value: "<unknown>", isValid: false)
		}
		if let leafPins = testValues["TestLeaf"] as? [String],
		   leafPins.count == 1  {
			self.leafPin = PinDisplay(value: leafPins[0], isValid: leafPins[0] == expectedLeaf)
		} else {
			self.leafPin = PinDisplay(value: "<unknown>", isValid: false)
		}
		canTest = true
	}
}

#Preview {
    ContentView()
}
